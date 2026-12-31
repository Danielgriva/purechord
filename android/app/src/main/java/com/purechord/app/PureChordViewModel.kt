package com.purechord.app

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import com.purechord.app.audio.RoomHasher
import com.purechord.app.model.AudioBitrate
import com.purechord.app.model.AudioPreset
import com.purechord.app.model.MicSourceOption
import com.purechord.app.model.StudioCallState
import com.purechord.app.model.StudioSettings
import com.purechord.app.model.VideoQuality
import com.purechord.app.webrtc.PureChordEngine
import kotlinx.coroutines.flow.StateFlow
import org.webrtc.EglBase
import org.webrtc.VideoSink

class PureChordViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences("purechord_studio_prefs", Context.MODE_PRIVATE)

    private val engine = PureChordEngine(
        appContext = application.applicationContext,
        signalingBaseUrl = BuildConfig.SIGNALING_BASE_URL,
    )

    val uiState: StateFlow<StudioCallState> = engine.state
    val eglBaseContext: EglBase.Context get() = engine.eglBase.eglBaseContext

    init {
        val savedRoom = prefs.getString(KEY_ROOM, "") ?: ""
        val savedName = prefs.getString(KEY_NAME, "Guitarist") ?: "Guitarist"
        val savedVideo = prefs.getBoolean(KEY_START_VIDEO, false)
        val savedPreset = runCatching {
            AudioPreset.valueOf(prefs.getString(KEY_PRESET, AudioPreset.STUDIO_RAW.name)!!)
        }.getOrDefault(AudioPreset.STUDIO_RAW)
        val savedBitrate = runCatching {
            AudioBitrate.valueOf(prefs.getString(KEY_BITRATE, AudioBitrate.KBPS_510.name)!!)
        }.getOrDefault(AudioBitrate.KBPS_510)
        val savedMic = runCatching {
            MicSourceOption.valueOf(prefs.getString(KEY_MIC_SOURCE, MicSourceOption.AUTO_RAW.name)!!)
        }.getOrDefault(MicSourceOption.AUTO_RAW)
        val savedVideoQ = runCatching {
            VideoQuality.valueOf(prefs.getString(KEY_VIDEO_QUALITY, VideoQuality.HD_1080P_30.name)!!)
        }.getOrDefault(VideoQuality.HD_1080P_30)
        val savedStereo = prefs.getBoolean(KEY_STEREO, true)
        val savedCbr = prefs.getBoolean(KEY_CBR, true)
        val savedHiFi = prefs.getBoolean(KEY_HIFI_PLAYBACK, true)

        val settings = StudioSettings(
            audioPreset = savedPreset,
            audioBitrate = savedBitrate,
            stereoEnabled = savedStereo,
            constantBitrate = savedCbr,
            micSource = savedMic,
            videoQuality = savedVideoQ,
            hiFiMediaPlayback = savedHiFi,
        )

        engine.updateLobbyInputs(
            roomPasscode = savedRoom,
            displayName = savedName,
            startWithVideo = savedVideo,
            settings = settings,
        )
    }

    fun onPermissionsUpdated() {
        engine.refreshHardwareCapabilities()
    }

    fun setRoomPasscode(value: String) {
        prefs.edit().putString(KEY_ROOM, value).apply()
        engine.updateLobbyInputs(roomPasscode = value)
    }

    fun generateRoomPasscode(): String {
        val code = RoomHasher.generateFriendlyPasscode()
        setRoomPasscode(code)
        return code
    }

    fun setDisplayName(value: String) {
        prefs.edit().putString(KEY_NAME, value).apply()
        engine.updateLobbyInputs(displayName = value)
    }

    fun setStartWithVideo(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_START_VIDEO, enabled).apply()
        engine.updateLobbyInputs(startWithVideo = enabled)
    }

    fun updateSettings(transform: (StudioSettings) -> StudioSettings) {
        val updated = transform(uiState.value.settings)
        persistSettings(updated)
        engine.updateSettingsMidCall(updated)
    }

    fun joinSession() {
        val s = uiState.value
        persistSettings(s.settings)
        prefs.edit()
            .putString(KEY_ROOM, s.roomPasscode.trim())
            .putString(KEY_NAME, s.displayName.trim())
            .putBoolean(KEY_START_VIDEO, s.startWithVideo)
            .apply()
        engine.joinRoom(
            roomPasscode = s.roomPasscode,
            displayName = s.displayName,
            startWithVideo = s.startWithVideo,
            settings = s.settings,
        )
    }

    fun leaveSession() = engine.leaveRoom()
    fun toggleMicMute() = engine.toggleMicMute()
    fun toggleVideo(hasCameraPermission: Boolean) = engine.toggleVideo(hasCameraPermission)
    fun switchCamera() = engine.switchCamera()
    fun setListenerGain(gain: Float) = engine.setListenerGain(gain)
    fun toggleCommSpeakerRoute() = engine.toggleCommSpeakerRoute()
    fun attachLocalVideoSink(sink: VideoSink) = engine.attachLocalVideoSink(sink)
    fun detachLocalVideoSink(sink: VideoSink) = engine.detachLocalVideoSink(sink)
    fun attachRemoteVideoSink(sink: VideoSink) = engine.attachRemoteVideoSink(sink)
    fun detachRemoteVideoSink(sink: VideoSink) = engine.detachRemoteVideoSink(sink)

    private fun persistSettings(settings: StudioSettings) {
        prefs.edit()
            .putString(KEY_PRESET, settings.audioPreset.name)
            .putString(KEY_BITRATE, settings.audioBitrate.name)
            .putString(KEY_MIC_SOURCE, settings.micSource.name)
            .putString(KEY_VIDEO_QUALITY, settings.videoQuality.name)
            .putBoolean(KEY_STEREO, settings.stereoEnabled)
            .putBoolean(KEY_CBR, settings.constantBitrate)
            .putBoolean(KEY_HIFI_PLAYBACK, settings.hiFiMediaPlayback)
            .apply()
    }

    override fun onCleared() {
        engine.release()
        super.onCleared()
    }

    companion object {
        private const val KEY_ROOM = "room_passcode"
        private const val KEY_NAME = "display_name"
        private const val KEY_START_VIDEO = "start_video"
        private const val KEY_PRESET = "audio_preset"
        private const val KEY_BITRATE = "audio_bitrate"
        private const val KEY_MIC_SOURCE = "mic_source"
        private const val KEY_VIDEO_QUALITY = "video_quality"
        private const val KEY_STEREO = "stereo_enabled"
        private const val KEY_CBR = "cbr_enabled"
        private const val KEY_HIFI_PLAYBACK = "hifi_playback"
    }
}
