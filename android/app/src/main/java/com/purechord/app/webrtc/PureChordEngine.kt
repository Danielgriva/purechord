package com.purechord.app.webrtc

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.purechord.app.audio.AudioLevelMeter
import com.purechord.app.audio.ResolvedAudioConfig
import com.purechord.app.audio.RoomHasher
import com.purechord.app.audio.SdpMusicTuner
import com.purechord.app.audio.StudioAudioController
import com.purechord.app.model.CallPhase
import com.purechord.app.model.CallTelemetry
import com.purechord.app.model.HardwareCapabilities
import com.purechord.app.model.StudioCallState
import com.purechord.app.model.StudioSettings
import com.purechord.app.model.VideoQuality
import com.purechord.app.service.CallForegroundService
import com.purechord.app.signaling.SignalingClient
import com.purechord.app.signaling.SignalingEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.AudioTrackSink
import org.webrtc.Camera1Enumerator
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraEnumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpParameters
import org.webrtc.RtpReceiver
import org.webrtc.RtpSender
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSink
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.AudioDeviceModule
import org.webrtc.audio.JavaAudioDeviceModule
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class PureChordEngine(
    private val appContext: Context,
    private val signalingBaseUrl: String,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val rtcExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "PureChord-RTC").apply { isDaemon = true }
    }
    private val mainHandler = Handler(Looper.getMainLooper())

    val eglBase: EglBase = EglBase.create()

    private val _state = MutableStateFlow(StudioCallState())
    val state: StateFlow<StudioCallState> = _state.asStateFlow()

    private val audioController = StudioAudioController(appContext) { caps ->
        _state.update { it.copy(hardware = caps) }
    }

    private val signalingClient = SignalingClient(
        baseUrl = signalingBaseUrl,
        scope = scope,
        onEvent = { event -> rtcExecutor.execute { handleSignalingEvent(event) } },
    )

    private var audioDeviceModule: AudioDeviceModule? = null
    private var peerConnectionFactory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var iceServers: List<PeerConnection.IceServer> = emptyList()
    private var turnAvailable: Boolean = false

    private var localAudioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var localAudioSender: RtpSender? = null

    private var videoCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var localVideoSource: VideoSource? = null
    private var localVideoTrack: VideoTrack? = null
    private var localVideoSender: RtpSender? = null

    private var remoteAudioTrack: AudioTrack? = null
    private var remoteVideoTrack: VideoTrack? = null

    @Volatile
    private var localVideoSink: VideoSink? = null

    @Volatile
    private var remoteVideoSink: VideoSink? = null

    private var polite: Boolean = false
    private var makingOffer: Boolean = false
    private var ignoreOffer: Boolean = false
    private var isSettingRemoteAnswerPending: Boolean = false
    private var remotePeerPresent: Boolean = false
    private var activeRoomHash: String = ""
    private var activeSettings: StudioSettings = StudioSettings()
    private var callActive: Boolean = false

    private val pendingRemoteCandidates = mutableListOf<IceCandidate>()
    private var joinJob: Job? = null
    private var statsJob: Job? = null
    private var timerJob: Job? = null

    private var prevAudioSentBytes = 0L
    private var prevAudioSentTs = 0.0
    private var prevAudioRecvBytes = 0L
    private var prevAudioRecvTs = 0.0
    private var prevVideoSentBytes = 0L
    private var prevVideoSentTs = 0.0
    private var prevVideoRecvBytes = 0L
    private var prevVideoRecvTs = 0.0
    private var lastLocalMeterMs = 0L
    private var lastRemoteMeterMs = 0L

    @Volatile
    private var remoteVideoSignaledEnabled: Boolean? = null

    private val remoteFrameDetectorSink = VideoSink { _ ->
        if (remoteVideoSignaledEnabled != false && !_state.value.remoteVideoActive) {
            _state.update { it.copy(remoteVideoActive = true) }
        }
    }

    private val remoteAudioSink = AudioTrackSink { audioData: ByteBuffer, bitsPerSample: Int, _: Int, channelCount: Int, numberOfFrames: Int, _: Long ->
        val now = System.currentTimeMillis()
        if (now - lastRemoteMeterMs < 45) return@AudioTrackSink
        lastRemoteMeterMs = now
        val reading = AudioLevelMeter.measurePcm16Buffer(
            buffer = audioData,
            bitsPerSample = bitsPerSample,
            sampleCount = numberOfFrames * channelCount,
        )
        _state.update { current ->
            val smoothed = current.remoteAudioLevel * 0.45f + reading.normalizedLevel * 0.55f
            current.copy(remoteAudioLevel = smoothed)
        }
    }

    init {
        ensureWebRtcInitialized(appContext)
        audioController.startMonitoring()
    }

    fun refreshHardwareCapabilities() {
        _state.update { it.copy(hardware = audioController.inspectCapabilities()) }
    }

    fun updateLobbyInputs(
        roomPasscode: String = _state.value.roomPasscode,
        displayName: String = _state.value.displayName,
        startWithVideo: Boolean = _state.value.startWithVideo,
        settings: StudioSettings = _state.value.settings,
    ) {
        activeSettings = settings
        _state.update {
            it.copy(
                roomPasscode = roomPasscode,
                displayName = displayName,
                startWithVideo = startWithVideo,
                settings = settings,
                errorMessage = null,
            )
        }
    }

    fun attachLocalVideoSink(sink: VideoSink) {
        rtcExecutor.execute {
            val prev = localVideoSink
            if (prev === sink) return@execute
            if (prev != null) {
                localVideoTrack?.removeSink(prev)
            }
            localVideoSink = sink
            localVideoTrack?.addSink(sink)
        }
    }

    fun detachLocalVideoSink(sink: VideoSink) {
        rtcExecutor.execute {
            localVideoTrack?.removeSink(sink)
            if (localVideoSink === sink) {
                localVideoSink = null
            }
        }
    }

    fun attachRemoteVideoSink(sink: VideoSink) {
        rtcExecutor.execute {
            val prev = remoteVideoSink
            if (prev === sink) return@execute
            if (prev != null) {
                remoteVideoTrack?.removeSink(prev)
            }
            remoteVideoSink = sink
            remoteVideoTrack?.addSink(sink)
        }
    }

    fun detachRemoteVideoSink(sink: VideoSink) {
        rtcExecutor.execute {
            remoteVideoTrack?.removeSink(sink)
            if (remoteVideoSink === sink) {
                remoteVideoSink = null
            }
        }
    }

    fun joinRoom(
        roomPasscode: String,
        displayName: String,
        startWithVideo: Boolean,
        settings: StudioSettings,
    ) {
        val trimmedRoom = roomPasscode.trim()
        if (trimmedRoom.length < 4) {
            _state.update {
                it.copy(errorMessage = "Enter a shared room passcode (at least 4 characters).")
            }
            return
        }

        val cleanName = displayName.trim().ifBlank { "Musician" }
        val roomHash = RoomHasher.hashPasscode(trimmedRoom)
        activeRoomHash = roomHash
        activeSettings = settings
        callActive = true

        _state.update {
            it.copy(
                phase = CallPhase.CONNECTING,
                roomPasscode = trimmedRoom,
                displayName = cleanName,
                startWithVideo = startWithVideo,
                videoEnabled = startWithVideo,
                micMuted = false,
                remoteVideoActive = false,
                remoteMicMuted = false,
                localAudioLevel = 0f,
                remoteAudioLevel = 0f,
                elapsedSeconds = 0L,
                errorMessage = null,
                statusBanner = "Fetching Cloudflare edge relays…",
                settings = settings,
            )
        }

        CallForegroundService.start(
            context = appContext,
            status = "${settings.audioPreset.shortLabel} · ${settings.audioBitrate.label}",
            includeCamera = startWithVideo,
        )

        joinJob?.cancel()
        joinJob = scope.launch {
            val iceResult = signalingClient.fetchIceServers(roomHash)
            if (!callActive) return@launch
            iceServers = iceResult.iceServers
            turnAvailable = iceResult.turnEnabled
            _state.update {
                it.copy(
                    telemetry = it.telemetry.copy(turnAvailable = turnAvailable),
                    statusBanner = "Initializing 48 kHz studio audio engine…",
                )
            }

            rtcExecutor.execute {
                if (!callActive) return@execute
                try {
                    buildMediaStackLocked(settings, startWithVideo)
                    createPeerConnectionLocked()
                    signalingClient.connect(roomHash, cleanName)
                } catch (t: Throwable) {
                    Log.e(TAG, "Failed to initialize media stack", t)
                    failSessionLocked("Audio engine initialization failed: ${t.message}")
                }
            }
        }
    }

    fun leaveRoom() {
        callActive = false
        joinJob?.cancel()
        joinJob = null
        statsJob?.cancel()
        timerJob?.cancel()
        signalingClient.disconnect()
        CallForegroundService.stop(appContext)

        rtcExecutor.execute {
            tearDownMediaAndPeerLocked(fullReset = true)
            audioController.deactivateAudioSession()
            _state.update {
                it.copy(
                    phase = CallPhase.LOBBY,
                    videoEnabled = false,
                    remoteVideoActive = false,
                    micMuted = false,
                    localAudioLevel = 0f,
                    localClipping = false,
                    remoteAudioLevel = 0f,
                    elapsedSeconds = 0L,
                    statusBanner = null,
                    errorMessage = null,
                    telemetry = CallTelemetry(),
                )
            }
        }
    }

    fun toggleMicMute() {
        rtcExecutor.execute {
            val nextMuted = !_state.value.micMuted
            localAudioTrack?.setEnabled(!nextMuted)
            _state.update {
                it.copy(
                    micMuted = nextMuted,
                    localAudioLevel = if (nextMuted) 0f else it.localAudioLevel,
                    localClipping = if (nextMuted) false else it.localClipping,
                )
            }
            pushMediaStateLocked()
        }
    }

    fun toggleVideo(cameraPermissionGranted: Boolean) {
        if (!cameraPermissionGranted) {
            _state.update {
                it.copy(statusBanner = "Camera permission is required to enable video.")
            }
            return
        }
        rtcExecutor.execute {
            if (!callActive || peerConnection == null) return@execute
            val enable = !_state.value.videoEnabled
            if (enable) {
                startLocalVideoLocked(activeSettings.videoQuality, _state.value.usingFrontCamera)
                CallForegroundService.start(
                    context = appContext,
                    status = "${activeSettings.audioPreset.shortLabel} · HD Video",
                    includeCamera = true,
                )
            } else {
                stopLocalVideoLocked()
                CallForegroundService.start(
                    context = appContext,
                    status = "${activeSettings.audioPreset.shortLabel} · ${activeSettings.audioBitrate.label}",
                    includeCamera = false,
                )
            }
            _state.update { it.copy(videoEnabled = enable) }
            pushMediaStateLocked()
            if (remotePeerPresent) {
                createAndSendOfferLocked()
            }
        }
    }

    fun switchCamera() {
        rtcExecutor.execute {
            val capturer = videoCapturer ?: return@execute
            capturer.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
                override fun onCameraSwitchDone(isFrontCamera: Boolean) {
                    _state.update { it.copy(usingFrontCamera = isFrontCamera) }
                }

                override fun onCameraSwitchError(errorDescription: String?) {
                    Log.w(TAG, "Camera switch error: $errorDescription")
                }
            })
        }
    }

    fun setListenerGain(gain: Float) {
        val clamped = gain.coerceIn(0f, 3.0f)
        _state.update { it.copy(listenerGain = clamped) }
        rtcExecutor.execute {
            remoteAudioTrack?.setVolume(clamped.toDouble())
        }
    }

    fun toggleCommSpeakerRoute() {
        val next = !_state.value.settings.useSpeakerphoneInCommMode
        val updated = _state.value.settings.copy(useSpeakerphoneInCommMode = next)
        activeSettings = updated
        _state.update { it.copy(settings = updated) }
        audioController.applyCommunicationRouting(next)
    }

    fun updateSettingsMidCall(newSettings: StudioSettings) {
        val previous = activeSettings
        activeSettings = newSettings
        _state.update { it.copy(settings = newSettings) }

        if (!callActive) return

        val needsAudioEngineRebuild =
            previous.audioPreset != newSettings.audioPreset ||
                previous.micSource != newSettings.micSource ||
                previous.stereoEnabled != newSettings.stereoEnabled ||
                previous.hiFiMediaPlayback != newSettings.hiFiMediaPlayback

        val videoQualityChanged = previous.videoQuality != newSettings.videoQuality

        rtcExecutor.execute {
            if (needsAudioEngineRebuild) {
                _state.update { it.copy(statusBanner = "Applying ${newSettings.audioPreset.shortLabel} audio engine…") }
                hotReloadMediaEngineLocked(newSettings)
            } else {
                applyAudioSenderParametersLocked()
                if (videoQualityChanged && _state.value.videoEnabled) {
                    val q = newSettings.videoQuality
                    try {
                        videoCapturer?.changeCaptureFormat(q.width, q.height, q.fps)
                    } catch (_: Throwable) {
                    }
                    applyVideoSenderParametersLocked()
                }
                if (remotePeerPresent) {
                    createAndSendOfferLocked()
                }
            }
            pushMediaStateLocked()
        }
    }

    private fun hotReloadMediaEngineLocked(settings: StudioSettings) {
        val keepVideo = _state.value.videoEnabled
        val keepMuted = _state.value.micMuted
        try {
            tearDownMediaAndPeerLocked(fullReset = false)
            buildMediaStackLocked(settings, keepVideo)
            localAudioTrack?.setEnabled(!keepMuted)
            createPeerConnectionLocked()
            if (remotePeerPresent) {
                createAndSendOfferLocked()
            }
            _state.update { it.copy(statusBanner = null) }
        } catch (t: Throwable) {
            Log.e(TAG, "Mid-call engine reload failed", t)
            _state.update { it.copy(statusBanner = "Audio switch failed: ${t.message}") }
        }
    }

    private fun buildMediaStackLocked(settings: StudioSettings, withVideo: Boolean) {
        val resolved: ResolvedAudioConfig = audioController.resolveAudioConfig(settings)
        audioController.activateAudioSession(resolved, settings.useSpeakerphoneInCommMode)

        _state.update {
            it.copy(
                activeMicSourceLabel = resolved.audioSourceLabel,
                stereoInputActive = resolved.useStereoInput,
            )
        }

        val adm = JavaAudioDeviceModule.builder(appContext)
            .setAudioSource(resolved.audioSource)
            .setSampleRate(48_000)
            .setUseHardwareAcousticEchoCanceler(resolved.useHardwareAec)
            .setUseHardwareNoiseSuppressor(resolved.useHardwareNs)
            .setUseStereoInput(resolved.useStereoInput)
            .setUseStereoOutput(true)
            .setUseLowLatency(true)
            .setAudioAttributes(resolved.audioAttributes)
            .setSamplesReadyCallback { samples ->
                val now = System.currentTimeMillis()
                if (now - lastLocalMeterMs < 40) return@setSamplesReadyCallback
                lastLocalMeterMs = now
                if (_state.value.micMuted) return@setSamplesReadyCallback
                val reading = AudioLevelMeter.measurePcm16(samples.data)
                _state.update { current ->
                    val smoothed = current.localAudioLevel * 0.4f + reading.normalizedLevel * 0.6f
                    current.copy(
                        localAudioLevel = smoothed,
                        localClipping = reading.isClipping,
                    )
                }
            }
            .createAudioDeviceModule()
        audioDeviceModule = adm

        val encoderFactory = DefaultVideoEncoderFactory(
            eglBase.eglBaseContext,
            /* enableIntelVp8Encoder = */ true,
            /* enableH264HighProfile = */ true,
        )
        val decoderFactory = DefaultVideoDecoderFactory(eglBase.eglBaseContext)

        val factory = PeerConnectionFactory.builder()
            .setAudioDeviceModule(adm)
            .setVideoEncoderFactory(encoderFactory)
            .setVideoDecoderFactory(decoderFactory)
            .createPeerConnectionFactory()
        peerConnectionFactory = factory

        val audioConstraints = buildAudioConstraints(settings)
        val audioSource = factory.createAudioSource(audioConstraints)
        localAudioSource = audioSource
        val audioTrack = factory.createAudioTrack("purechord-audio", audioSource)
        audioTrack.setEnabled(!_state.value.micMuted)
        localAudioTrack = audioTrack

        if (withVideo) {
            startLocalVideoLocked(settings.videoQuality, _state.value.usingFrontCamera)
        }
    }

    private fun buildAudioConstraints(settings: StudioSettings): MediaConstraints {
        val preset = settings.audioPreset
        val aec = preset.useEchoCancellation.toString()
        val ns = preset.useNoiseSuppression.toString()
        val agc = preset.useAutoGainControl.toString()
        val hpf = preset.useHighpassFilter.toString()

        return MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", aec))
            mandatory.add(MediaConstraints.KeyValuePair("echoCancellation", aec))
            mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", ns))
            mandatory.add(MediaConstraints.KeyValuePair("noiseSuppression", ns))
            mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", agc))
            mandatory.add(MediaConstraints.KeyValuePair("autoGainControl", agc))
            mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", hpf))
            mandatory.add(MediaConstraints.KeyValuePair("googTypingNoiseDetection", ns))
            mandatory.add(MediaConstraints.KeyValuePair("googAudioMirroring", "false"))
            mandatory.add(MediaConstraints.KeyValuePair("googNoiseReduction", ns))
        }
    }

    private fun startLocalVideoLocked(quality: VideoQuality, frontCamera: Boolean) {
        val factory = peerConnectionFactory ?: return
        stopLocalVideoLocked()

        val enumerator: CameraEnumerator = if (Camera2Enumerator.isSupported(appContext)) {
            Camera2Enumerator(appContext)
        } else {
            Camera1Enumerator(true)
        }

        val deviceNames = enumerator.deviceNames
        val chosenName = deviceNames.firstOrNull {
            if (frontCamera) enumerator.isFrontFacing(it) else enumerator.isBackFacing(it)
        } ?: deviceNames.firstOrNull() ?: return

        val capturer = enumerator.createCapturer(chosenName, null) ?: return
        val helper = SurfaceTextureHelper.create("PureChord-Capture", eglBase.eglBaseContext)
        val source = factory.createVideoSource(capturer.isScreencast)
        capturer.initialize(helper, appContext, source.capturerObserver)

        val (targetW, targetH, targetFps) = pickBestCaptureFormat(enumerator, chosenName, quality)
        capturer.startCapture(targetW, targetH, targetFps)

        val track = factory.createVideoTrack("purechord-video", source)
        track.setEnabled(true)
        localVideoSink?.let { track.addSink(it) }

        videoCapturer = capturer
        surfaceTextureHelper = helper
        localVideoSource = source
        localVideoTrack = track

        val pc = peerConnection
        if (pc != null) {
            localVideoSender = pc.addTrack(track, listOf("purechord-stream"))
            applyVideoSenderParametersLocked()
        }
    }

    private fun pickBestCaptureFormat(
        enumerator: CameraEnumerator,
        deviceName: String,
        desired: VideoQuality,
    ): Triple<Int, Int, Int> {
        val supported = try {
            enumerator.getSupportedFormats(deviceName)
        } catch (_: Throwable) {
            null
        } ?: return Triple(desired.width, desired.height, desired.fps)

        if (supported.isEmpty()) return Triple(desired.width, desired.height, desired.fps)

        val best = supported.minByOrNull { fmt ->
            val pixelDiff = kotlin.math.abs((fmt.width * fmt.height) - (desired.width * desired.height))
            val maxFps = (fmt.framerate.max / 1000).coerceAtLeast(15)
            val fpsPenalty = if (maxFps >= desired.fps) 0 else (desired.fps - maxFps) * 100_000
            pixelDiff + fpsPenalty
        } ?: return Triple(desired.width, desired.height, desired.fps)

        val maxSupportedFps = (best.framerate.max / 1000).coerceIn(15, 60)
        val fps = minOf(desired.fps, maxSupportedFps)
        return Triple(best.width, best.height, fps)
    }

    private fun stopLocalVideoLocked() {
        localVideoSink?.let { sink -> localVideoTrack?.removeSink(sink) }
        localVideoSender?.let { sender ->
            try {
                peerConnection?.removeTrack(sender)
            } catch (_: Throwable) {
            }
        }
        localVideoSender = null
        try {
            videoCapturer?.stopCapture()
        } catch (_: Throwable) {
        }
        try {
            videoCapturer?.dispose()
        } catch (_: Throwable) {
        }
        videoCapturer = null
        try {
            localVideoTrack?.dispose()
        } catch (_: Throwable) {
        }
        localVideoTrack = null
        try {
            localVideoSource?.dispose()
        } catch (_: Throwable) {
        }
        localVideoSource = null
        try {
            surfaceTextureHelper?.dispose()
        } catch (_: Throwable) {
        }
        surfaceTextureHelper = null
    }

    private fun createPeerConnectionLocked() {
        val factory = peerConnectionFactory ?: return
        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
            rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
            iceTransportsType = PeerConnection.IceTransportsType.ALL
        }

        val pc = factory.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onSignalingChange(newState: PeerConnection.SignalingState?) {}

            override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) {
                rtcExecutor.execute {
                    when (newState) {
                        PeerConnection.IceConnectionState.CONNECTED,
                        PeerConnection.IceConnectionState.COMPLETED,
                        -> {
                            _state.update {
                                it.copy(phase = CallPhase.CONNECTED, statusBanner = null)
                            }
                            startStatsAndTimer()
                            applyAudioSenderParametersLocked()
                            applyVideoSenderParametersLocked()
                            pushMediaStateLocked()
                        }

                        PeerConnection.IceConnectionState.DISCONNECTED -> {
                            _state.update {
                                it.copy(
                                    phase = CallPhase.RECONNECTING,
                                    statusBanner = "Network hiccup — restoring studio link…",
                                )
                            }
                        }

                        PeerConnection.IceConnectionState.FAILED -> {
                            _state.update {
                                it.copy(
                                    phase = CallPhase.RECONNECTING,
                                    statusBanner = "Switching relay path via Cloudflare TURN…",
                                )
                            }
                            peerConnection?.restartIce()
                            if (remotePeerPresent && !polite) {
                                createAndSendOfferLocked(iceRestart = true)
                            }
                        }

                        else -> {}
                    }
                }
            }

            override fun onIceConnectionReceivingChange(receiving: Boolean) {}
            override fun onIceGatheringChange(newState: PeerConnection.IceGatheringState?) {}

            override fun onIceCandidate(candidate: IceCandidate?) {
                candidate ?: return
                signalingClient.sendCandidate(
                    candidate = candidate.sdp,
                    sdpMid = candidate.sdpMid,
                    sdpMLineIndex = candidate.sdpMLineIndex,
                )
            }

            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
            override fun onAddStream(stream: MediaStream?) {}
            override fun onRemoveStream(stream: MediaStream?) {}
            override fun onDataChannel(dataChannel: DataChannel?) {}
            override fun onRenegotiationNeeded() {}

            override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) {
                val track = receiver?.track() ?: return
                rtcExecutor.execute { attachRemoteTrackLocked(track) }
            }

            override fun onTrack(transceiver: RtpTransceiver?) {
                val track = transceiver?.receiver?.track() ?: return
                rtcExecutor.execute { attachRemoteTrackLocked(track) }
            }
        }) ?: error("PeerConnection creation returned null")

        peerConnection = pc

        localAudioTrack?.let { track ->
            localAudioSender = pc.addTrack(track, listOf("purechord-stream"))
            applyAudioSenderParametersLocked()
        }
        localVideoTrack?.let { track ->
            localVideoSender = pc.addTrack(track, listOf("purechord-stream"))
            applyVideoSenderParametersLocked()
        }
    }

    private fun attachRemoteTrackLocked(track: org.webrtc.MediaStreamTrack) {
        when (track) {
            is AudioTrack -> {
                remoteAudioTrack?.removeSink(remoteAudioSink)
                remoteAudioTrack = track
                track.setEnabled(true)
                track.setVolume(_state.value.listenerGain.toDouble())
                track.addSink(remoteAudioSink)
            }

            is VideoTrack -> {
                remoteVideoTrack?.removeSink(remoteFrameDetectorSink)
                remoteVideoSink?.let { sink -> remoteVideoTrack?.removeSink(sink) }
                remoteVideoTrack = track
                track.setEnabled(true)
                track.addSink(remoteFrameDetectorSink)
                remoteVideoSink?.let { sink -> track.addSink(sink) }
                if (remoteVideoSignaledEnabled == true) {
                    _state.update { it.copy(remoteVideoActive = true) }
                }
            }
        }
    }

    private fun applyAudioSenderParametersLocked() {
        val sender = localAudioSender ?: return
        try {
            val params = sender.parameters
            val encodings = params.encodings
            if (encodings.isNotEmpty()) {
                val enc = encodings[0]
                enc.maxBitrateBps = activeSettings.audioBitrate.bps
                enc.minBitrateBps = minOf(128_000, activeSettings.audioBitrate.bps)
                enc.bitratePriority = 4.0
                enc.networkPriority = 3
                enc.adaptiveAudioPacketTime = false
                sender.parameters = params
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to set audio RTP sender params", t)
        }
    }

    private fun applyVideoSenderParametersLocked() {
        val sender = localVideoSender ?: return
        val q = activeSettings.videoQuality
        try {
            val params = sender.parameters
            params.degradationPreference = if (q.preferSmoothFps) {
                RtpParameters.DegradationPreference.MAINTAIN_FRAMERATE
            } else {
                RtpParameters.DegradationPreference.MAINTAIN_RESOLUTION
            }
            val encodings = params.encodings
            if (encodings.isNotEmpty()) {
                val enc = encodings[0]
                enc.maxBitrateBps = q.maxBitrateBps
                enc.maxFramerate = q.fps
                enc.bitratePriority = 1.0
                sender.parameters = params
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to set video RTP sender params", t)
        }
    }

    private fun handleSignalingEvent(event: SignalingEvent) {
        if (!callActive) return
        when (event) {
            is SignalingEvent.SocketState -> {
                if (event.reconnecting) {
                    _state.update {
                        it.copy(
                            statusBanner = "Signaling disconnected — reconnecting…",
                        )
                    }
                }
            }

            is SignalingEvent.Welcome -> {
                polite = event.polite
                remotePeerPresent = event.peerPresent
                _state.update {
                    it.copy(
                        phase = if (event.peerPresent) CallPhase.NEGOTIATING else CallPhase.WAITING_FOR_PARTNER,
                        remoteName = event.remoteName ?: "Partner",
                        statusBanner = if (event.peerPresent) {
                            "Partner is in the studio — negotiating 48 kHz audio…"
                        } else {
                            "Waiting for partner to enter the same room passcode…"
                        },
                    )
                }
            }

            is SignalingEvent.PeerJoined -> {
                remotePeerPresent = true
                _state.update {
                    it.copy(
                        phase = CallPhase.NEGOTIATING,
                        remoteName = event.name,
                        statusBanner = "${event.name} joined — locking studio link…",
                    )
                }
                if (event.shouldInitiate) {
                    createAndSendOfferLocked()
                }
            }

            is SignalingEvent.PeerLeft -> {
                remotePeerPresent = false
                remoteVideoSignaledEnabled = null
                remoteVideoTrack?.removeSink(remoteFrameDetectorSink)
                remoteVideoSink?.let { sink -> remoteVideoTrack?.removeSink(sink) }
                remoteVideoTrack = null
                remoteAudioTrack?.removeSink(remoteAudioSink)
                remoteAudioTrack = null
                statsJob?.cancel()
                timerJob?.cancel()
                resetPeerConnectionForNextPartnerLocked()
                _state.update {
                    it.copy(
                        phase = CallPhase.WAITING_FOR_PARTNER,
                        remoteVideoActive = false,
                        remoteAudioLevel = 0f,
                        elapsedSeconds = 0L,
                        statusBanner = "${event.name} left — waiting for reconnect…",
                        telemetry = CallTelemetry(turnAvailable = turnAvailable),
                    )
                }
            }

            is SignalingEvent.RemoteDescription -> {
                handleRemoteDescriptionLocked(event.type, event.sdp)
            }

            is SignalingEvent.RemoteCandidate -> {
                val candidate = IceCandidate(event.sdpMid, event.sdpMLineIndex, event.candidate)
                val pc = peerConnection
                if (pc == null || pc.remoteDescription == null) {
                    pendingRemoteCandidates.add(candidate)
                } else {
                    try {
                        pc.addIceCandidate(candidate)
                    } catch (t: Throwable) {
                        if (!ignoreOffer) Log.w(TAG, "addIceCandidate failed", t)
                    }
                }
            }

            is SignalingEvent.RemoteMediaState -> {
                if (event.videoEnabled != null) {
                    remoteVideoSignaledEnabled = event.videoEnabled
                }
                _state.update { current ->
                    current.copy(
                        remoteMicMuted = event.micMuted ?: current.remoteMicMuted,
                        remoteVideoActive = event.videoEnabled ?: current.remoteVideoActive,
                    )
                }
            }

            is SignalingEvent.RoomFull -> {
                failSessionLocked(event.message)
            }

            is SignalingEvent.Error -> {
                _state.update { it.copy(statusBanner = event.message) }
            }
        }
    }

    private fun createAndSendOfferLocked(iceRestart: Boolean = false) {
        val pc = peerConnection ?: return
        makingOffer = true
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
            if (iceRestart) {
                mandatory.add(MediaConstraints.KeyValuePair("IceRestart", "true"))
            }
        }
        pc.createOffer(object : SimpleSdpObserver("createOffer") {
            override fun onCreateSuccess(desc: SessionDescription?) {
                rtcExecutor.execute {
                    if (desc == null || peerConnection == null) {
                        makingOffer = false
                        return@execute
                    }
                    val tuned = SessionDescription(
                        desc.type,
                        SdpMusicTuner.tuneSdp(desc.description, activeSettings),
                    )
                    peerConnection?.setLocalDescription(object : SimpleSdpObserver("setLocalOffer") {
                        override fun onSetSuccess() {
                            rtcExecutor.execute {
                                makingOffer = false
                                signalingClient.sendDescription(
                                    type = tuned.type.canonicalForm(),
                                    sdp = tuned.description,
                                )
                                applyAudioSenderParametersLocked()
                                applyVideoSenderParametersLocked()
                            }
                        }

                        override fun onSetFailure(error: String?) {
                            super.onSetFailure(error)
                            rtcExecutor.execute { makingOffer = false }
                        }
                    }, tuned)
                }
            }

            override fun onCreateFailure(error: String?) {
                super.onCreateFailure(error)
                rtcExecutor.execute { makingOffer = false }
            }
        }, constraints)
    }

    private fun handleRemoteDescriptionLocked(typeStr: String, rawSdp: String) {
        val pc = peerConnection ?: return
        val sdpType = SessionDescription.Type.fromCanonicalForm(typeStr)
        val isOffer = sdpType == SessionDescription.Type.OFFER

        val readyForOffer = !makingOffer &&
            (pc.signalingState() == PeerConnection.SignalingState.STABLE || isSettingRemoteAnswerPending)
        val offerCollision = isOffer && !readyForOffer

        ignoreOffer = !polite && offerCollision
        if (ignoreOffer) {
            return
        }

        isSettingRemoteAnswerPending = sdpType == SessionDescription.Type.ANSWER
        val tunedRemote = SessionDescription(
            sdpType,
            SdpMusicTuner.tuneSdp(rawSdp, activeSettings),
        )

        pc.setRemoteDescription(object : SimpleSdpObserver("setRemoteDescription") {
            override fun onSetSuccess() {
                rtcExecutor.execute {
                    isSettingRemoteAnswerPending = false
                    flushPendingCandidatesLocked()
                    if (isOffer) {
                        createAndSendAnswerLocked()
                    } else {
                        applyAudioSenderParametersLocked()
                        applyVideoSenderParametersLocked()
                    }
                }
            }

            override fun onSetFailure(error: String?) {
                super.onSetFailure(error)
                rtcExecutor.execute { isSettingRemoteAnswerPending = false }
            }
        }, tunedRemote)
    }

    private fun createAndSendAnswerLocked() {
        val pc = peerConnection ?: return
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
        }
        pc.createAnswer(object : SimpleSdpObserver("createAnswer") {
            override fun onCreateSuccess(desc: SessionDescription?) {
                rtcExecutor.execute {
                    if (desc == null || peerConnection == null) return@execute
                    val tuned = SessionDescription(
                        desc.type,
                        SdpMusicTuner.tuneSdp(desc.description, activeSettings),
                    )
                    peerConnection?.setLocalDescription(object : SimpleSdpObserver("setLocalAnswer") {
                        override fun onSetSuccess() {
                            rtcExecutor.execute {
                                signalingClient.sendDescription(
                                    type = tuned.type.canonicalForm(),
                                    sdp = tuned.description,
                                )
                                applyAudioSenderParametersLocked()
                                applyVideoSenderParametersLocked()
                            }
                        }
                    }, tuned)
                }
            }
        }, constraints)
    }

    private fun flushPendingCandidatesLocked() {
        val pc = peerConnection ?: return
        val iterator = pendingRemoteCandidates.iterator()
        while (iterator.hasNext()) {
            val cand = iterator.next()
            try {
                pc.addIceCandidate(cand)
            } catch (_: Throwable) {
            }
            iterator.remove()
        }
    }

    private fun resetPeerConnectionForNextPartnerLocked() {
        pendingRemoteCandidates.clear()
        makingOffer = false
        ignoreOffer = false
        isSettingRemoteAnswerPending = false
        localAudioSender = null
        localVideoSender = null
        try {
            peerConnection?.close()
            peerConnection?.dispose()
        } catch (_: Throwable) {
        }
        peerConnection = null
        if (callActive) {
            createPeerConnectionLocked()
        }
    }

    private fun pushMediaStateLocked() {
        signalingClient.sendMediaState(
            micMuted = _state.value.micMuted,
            videoEnabled = _state.value.videoEnabled,
            audioPreset = activeSettings.audioPreset.name,
            bitrateKbps = activeSettings.audioBitrate.kbps,
        )
    }

    private fun startStatsAndTimer() {
        if (timerJob?.isActive != true) {
            timerJob = scope.launch {
                while (isActive && callActive) {
                    delay(1_000)
                    _state.update { it.copy(elapsedSeconds = it.elapsedSeconds + 1) }
                }
            }
        }
        if (statsJob?.isActive != true) {
            prevAudioSentBytes = 0L
            prevAudioSentTs = 0.0
            prevAudioRecvBytes = 0L
            prevAudioRecvTs = 0.0
            prevVideoSentBytes = 0L
            prevVideoSentTs = 0.0
            prevVideoRecvBytes = 0L
            prevVideoRecvTs = 0.0

            statsJob = scope.launch(Dispatchers.Default) {
                while (isActive && callActive) {
                    delay(1_200)
                    rtcExecutor.execute { pollWebRtcStatsLocked() }
                }
            }
        }
    }

    private fun pollWebRtcStatsLocked() {
        val pc = peerConnection ?: return
        pc.getStats { report ->
            val statsMap = report.statsMap
            var audioSendKbps = _state.value.telemetry.audioSendKbps
            var audioRecvKbps = _state.value.telemetry.audioRecvKbps
            var videoSendKbps = 0
            var videoRecvKbps = 0
            var resolution = ""
            var fps = 0
            var rttMs: Int? = _state.value.telemetry.rttMs
            var jitterMs: Int? = _state.value.telemetry.jitterMs
            var packetLossPct = 0f
            var audioCodec = "Opus 48 kHz"
            var path = _state.value.telemetry.connectionPath

            for (stat in statsMap.values) {
                when (stat.type) {
                    "outbound-rtp" -> {
                        val kind = (stat.members["kind"] ?: stat.members["mediaType"]) as? String
                        val bytes = (stat.members["bytesSent"] as? Number)?.toLong() ?: 0L
                        val ts = stat.timestampUs / 1_000_000.0
                        if (kind == "audio") {
                            if (prevAudioSentTs > 0 && ts > prevAudioSentTs) {
                                audioSendKbps = (((bytes - prevAudioSentBytes) * 8.0) / (ts - prevAudioSentTs) / 1000.0)
                                    .toInt().coerceAtLeast(0)
                            }
                            prevAudioSentBytes = bytes
                            prevAudioSentTs = ts
                            val codecId = stat.members["codecId"] as? String
                            val codecStat = codecId?.let { statsMap[it] }
                            val mime = codecStat?.members?.get("mimeType") as? String
                            val clockRate = (codecStat?.members?.get("clockRate") as? Number)?.toInt()
                            if (mime != null) {
                                val shortMime = mime.substringAfter('/').uppercase()
                                audioCodec = if (clockRate != null) "$shortMime ${clockRate / 1000} kHz" else shortMime
                            }
                        } else if (kind == "video") {
                            if (prevVideoSentTs > 0 && ts > prevVideoSentTs) {
                                videoSendKbps = (((bytes - prevVideoSentBytes) * 8.0) / (ts - prevVideoSentTs) / 1000.0)
                                    .toInt().coerceAtLeast(0)
                            }
                            prevVideoSentBytes = bytes
                            prevVideoSentTs = ts
                            val w = (stat.members["frameWidth"] as? Number)?.toInt() ?: 0
                            val h = (stat.members["frameHeight"] as? Number)?.toInt() ?: 0
                            val f = (stat.members["framesPerSecond"] as? Number)?.toInt() ?: 0
                            if (w > 0 && h > 0 && resolution.isEmpty()) {
                                resolution = "${minOf(w, h)}p"
                                fps = f
                            }
                        }
                    }

                    "inbound-rtp" -> {
                        val kind = (stat.members["kind"] ?: stat.members["mediaType"]) as? String
                        val bytes = (stat.members["bytesReceived"] as? Number)?.toLong() ?: 0L
                        val ts = stat.timestampUs / 1_000_000.0
                        if (kind == "audio") {
                            if (prevAudioRecvTs > 0 && ts > prevAudioRecvTs) {
                                audioRecvKbps = (((bytes - prevAudioRecvBytes) * 8.0) / (ts - prevAudioRecvTs) / 1000.0)
                                    .toInt().coerceAtLeast(0)
                            }
                            prevAudioRecvBytes = bytes
                            prevAudioRecvTs = ts
                            val jitterSec = (stat.members["jitter"] as? Number)?.toDouble()
                            if (jitterSec != null) jitterMs = (jitterSec * 1000.0).toInt()
                            val lost = (stat.members["packetsLost"] as? Number)?.toLong() ?: 0L
                            val received = (stat.members["packetsReceived"] as? Number)?.toLong() ?: 0L
                            val total = lost + received
                            if (total > 0) {
                                packetLossPct = ((lost.toFloat() / total.toFloat()) * 100f).coerceIn(0f, 100f)
                            }
                        } else if (kind == "video") {
                            if (prevVideoRecvTs > 0 && ts > prevVideoRecvTs) {
                                videoRecvKbps = (((bytes - prevVideoRecvBytes) * 8.0) / (ts - prevVideoRecvTs) / 1000.0)
                                    .toInt().coerceAtLeast(0)
                            }
                            prevVideoRecvBytes = bytes
                            prevVideoRecvTs = ts
                            val w = (stat.members["frameWidth"] as? Number)?.toInt() ?: 0
                            val h = (stat.members["frameHeight"] as? Number)?.toInt() ?: 0
                            val f = (stat.members["framesPerSecond"] as? Number)?.toInt() ?: 0
                            if (w > 0 && h > 0) {
                                resolution = "${minOf(w, h)}p"
                                fps = f
                            }
                        }
                    }

                    "candidate-pair" -> {
                        val nominated = stat.members["nominated"] as? Boolean == true
                        val stateStr = stat.members["state"] as? String
                        if (nominated && stateStr == "succeeded") {
                            val rttSec = (stat.members["currentRoundTripTime"] as? Number)?.toDouble()
                            if (rttSec != null) rttMs = (rttSec * 1000.0).toInt()
                            val localId = stat.members["localCandidateId"] as? String
                            val remoteId = stat.members["remoteCandidateId"] as? String
                            val localType = (localId?.let { statsMap[it] }?.members?.get("candidateType")) as? String
                            val remoteType = (remoteId?.let { statsMap[it] }?.members?.get("candidateType")) as? String
                            path = if (localType == "relay" || remoteType == "relay") {
                                "Cloudflare TURN"
                            } else {
                                "Direct P2P"
                            }
                        }
                    }
                }
            }

            _state.update { current ->
                current.copy(
                    telemetry = CallTelemetry(
                        audioSendKbps = audioSendKbps,
                        audioRecvKbps = audioRecvKbps,
                        videoSendKbps = videoSendKbps,
                        videoRecvKbps = videoRecvKbps,
                        videoResolution = resolution,
                        videoFps = fps,
                        rttMs = rttMs,
                        jitterMs = jitterMs,
                        packetLossPct = packetLossPct,
                        audioCodec = audioCodec,
                        connectionPath = path,
                        turnAvailable = turnAvailable,
                    ),
                )
            }
        }
    }

    private fun failSessionLocked(message: String) {
        callActive = false
        statsJob?.cancel()
        timerJob?.cancel()
        signalingClient.disconnect()
        CallForegroundService.stop(appContext)
        tearDownMediaAndPeerLocked(fullReset = true)
        audioController.deactivateAudioSession()
        _state.update {
            it.copy(
                phase = CallPhase.LOBBY,
                errorMessage = message,
                statusBanner = null,
            )
        }
    }

    private fun tearDownMediaAndPeerLocked(fullReset: Boolean) {
        pendingRemoteCandidates.clear()
        makingOffer = false
        ignoreOffer = false
        isSettingRemoteAnswerPending = false
        if (fullReset) {
            remotePeerPresent = false
            remoteVideoSignaledEnabled = null
        }

        remoteAudioTrack?.removeSink(remoteAudioSink)
        remoteAudioTrack = null
        remoteVideoTrack?.removeSink(remoteFrameDetectorSink)
        remoteVideoSink?.let { sink -> remoteVideoTrack?.removeSink(sink) }
        remoteVideoTrack = null

        stopLocalVideoLocked()

        localAudioSender = null
        try {
            localAudioTrack?.dispose()
        } catch (_: Throwable) {
        }
        localAudioTrack = null
        try {
            localAudioSource?.dispose()
        } catch (_: Throwable) {
        }
        localAudioSource = null

        try {
            peerConnection?.close()
            peerConnection?.dispose()
        } catch (_: Throwable) {
        }
        peerConnection = null

        try {
            peerConnectionFactory?.dispose()
        } catch (_: Throwable) {
        }
        peerConnectionFactory = null

        try {
            audioDeviceModule?.release()
        } catch (_: Throwable) {
        }
        audioDeviceModule = null
    }

    fun release() {
        leaveRoom()
        audioController.stopMonitoring()
        rtcExecutor.execute {
            try {
                eglBase.release()
            } catch (_: Throwable) {
            }
        }
        rtcExecutor.shutdown()
        mainHandler.removeCallbacksAndMessages(null)
    }

    private open class SimpleSdpObserver(private val label: String) : SdpObserver {
        override fun onCreateSuccess(sessionDescription: SessionDescription?) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(error: String?) {
            Log.e(TAG, "$label create failure: $error")
        }

        override fun onSetFailure(error: String?) {
            Log.e(TAG, "$label set failure: $error")
        }
    }

    companion object {
        private const val TAG = "PureChordEngine"
        private val webRtcInitialized = AtomicBoolean(false)

        private fun ensureWebRtcInitialized(context: Context) {
            if (webRtcInitialized.compareAndSet(false, true)) {
                PeerConnectionFactory.initialize(
                    PeerConnectionFactory.InitializationOptions.builder(context.applicationContext)
                        .setEnableInternalTracer(false)
                        .createInitializationOptions()
                )
            }
        }
    }
}
