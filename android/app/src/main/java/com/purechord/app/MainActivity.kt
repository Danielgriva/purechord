package com.purechord.app

import android.Manifest
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.purechord.app.model.CallPhase
import com.purechord.app.model.StudioCallState
import com.purechord.app.ui.components.StudioSettingsSheet
import com.purechord.app.ui.screens.CallScreen
import com.purechord.app.ui.screens.LobbyScreen
import com.purechord.app.ui.theme.PureChordTheme

class MainActivity : ComponentActivity() {

    private val viewModel: PureChordViewModel by viewModels()

    private val isInPipModeState = mutableStateOf(false)
    private val pendingCameraRequestFromPip = mutableStateOf(false)
    private var pipReceiverRegistered = false

    private val pipActionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_PIP_TOGGLE_MUTE -> {
                    viewModel.toggleMicMute()
                }

                ACTION_PIP_TOGGLE_CAMERA -> {
                    val currentVideoOn = viewModel.uiState.value.videoEnabled
                    if (currentVideoOn || hasPermission(Manifest.permission.CAMERA)) {
                        viewModel.toggleVideo(hasCameraPermission = true)
                    } else {
                        pendingCameraRequestFromPip.value = true
                        val bringFront = Intent(this@MainActivity, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                        }
                        startActivity(bringFront)
                    }
                }

                ACTION_PIP_HANG_UP -> {
                    viewModel.leaveSession()
                    updatePipParams(viewModel.uiState.value.copy(phase = CallPhase.LOBBY))
                    if (isInPictureInPictureMode) {
                        finish()
                    }
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )

        registerPipReceiver()

        setContent {
            PureChordTheme {
                val context = LocalContext.current
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                val isInPipMode by isInPipModeState
                val requestCamFromPip by pendingCameraRequestFromPip
                var showSettingsSheet by remember { mutableStateOf(false) }
                var pendingJoinAfterPerms by remember { mutableStateOf(false) }
                var pendingCameraToggleAfterPerms by remember { mutableStateOf(false) }

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions(),
                ) { results ->
                    viewModel.onPermissionsUpdated()
                    val audioGranted = results[Manifest.permission.RECORD_AUDIO] == true ||
                        hasPermission(Manifest.permission.RECORD_AUDIO)
                    val cameraGranted = results[Manifest.permission.CAMERA] == true ||
                        hasPermission(Manifest.permission.CAMERA)

                    if (pendingJoinAfterPerms) {
                        pendingJoinAfterPerms = false
                        if (audioGranted) {
                            if (state.startWithVideo && !cameraGranted) {
                                viewModel.setStartWithVideo(false)
                            }
                            viewModel.joinSession()
                        }
                    } else if (pendingCameraToggleAfterPerms) {
                        pendingCameraToggleAfterPerms = false
                        if (cameraGranted) {
                            viewModel.toggleVideo(hasCameraPermission = true)
                        }
                    }
                }

                // If user tapped "Open Cam" inside PiP before granting camera permission, prompt right away.
                LaunchedEffect(requestCamFromPip, isInPipMode) {
                    if (requestCamFromPip && !isInPipMode) {
                        pendingCameraRequestFromPip.value = false
                        if (hasPermission(Manifest.permission.CAMERA)) {
                            viewModel.toggleVideo(hasCameraPermission = true)
                        } else {
                            pendingCameraToggleAfterPerms = true
                            permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA))
                        }
                    }
                }

                // Dismiss bottom sheet automatically when minimizing into PiP.
                LaunchedEffect(isInPipMode) {
                    if (isInPipMode && showSettingsSheet) {
                        showSettingsSheet = false
                    }
                }

                // Keep Android PiP aspect ratio, auto-enter flag, and 3 RemoteActions synced live.
                LaunchedEffect(
                    state.phase,
                    state.micMuted,
                    state.videoEnabled,
                    state.remoteVideoActive,
                ) {
                    updatePipParams(state)
                }

                // Keep screen awake during active studio sessions.
                val keepScreenOn = state.phase != CallPhase.LOBBY
                DisposableEffect(keepScreenOn) {
                    if (keepScreenOn) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                    onDispose {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }

                LaunchedEffect(Unit) {
                    viewModel.onPermissionsUpdated()
                }

                if (state.phase == CallPhase.LOBBY) {
                    LobbyScreen(
                        state = state,
                        onRoomCodeChange = viewModel::setRoomPasscode,
                        onGenerateCode = { viewModel.generateRoomPasscode() },
                        onShareRoom = {
                            val code = state.roomPasscode.trim()
                            val shareText = "Join my PureChord raw-audio guitar session!\n" +
                                "Room Passcode: $code\n" +
                                "Web Companion (if not on Android): ${BuildConfig.SIGNALING_BASE_URL}"
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            }
                            context.startActivity(Intent.createChooser(intent, "Share PureChord Room"))
                        },
                        onDisplayNameChange = viewModel::setDisplayName,
                        onSelectVideoMode = viewModel::setStartWithVideo,
                        onSelectPreset = { preset ->
                            viewModel.updateSettings { it.copy(audioPreset = preset) }
                        },
                        onOpenSettings = { showSettingsSheet = true },
                        onJoinClick = {
                            val needed = mutableListOf<String>()
                            if (!hasPermission(Manifest.permission.RECORD_AUDIO)) {
                                needed.add(Manifest.permission.RECORD_AUDIO)
                            }
                            if (state.startWithVideo && !hasPermission(Manifest.permission.CAMERA)) {
                                needed.add(Manifest.permission.CAMERA)
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                !hasPermission(Manifest.permission.POST_NOTIFICATIONS)
                            ) {
                                needed.add(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            if (needed.isNotEmpty()) {
                                pendingJoinAfterPerms = true
                                permissionLauncher.launch(needed.toTypedArray())
                            } else {
                                viewModel.joinSession()
                            }
                        },
                    )
                } else {
                    CallScreen(
                        state = state,
                        eglBaseContext = viewModel.eglBaseContext,
                        isInPipMode = isInPipMode,
                        onAttachLocalSink = viewModel::attachLocalVideoSink,
                        onDetachLocalSink = viewModel::detachLocalVideoSink,
                        onAttachRemoteSink = viewModel::attachRemoteVideoSink,
                        onDetachRemoteSink = viewModel::detachRemoteVideoSink,
                        onToggleMute = viewModel::toggleMicMute,
                        onToggleVideo = {
                            if (!state.videoEnabled && !hasPermission(Manifest.permission.CAMERA)) {
                                pendingCameraToggleAfterPerms = true
                                permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA))
                            } else {
                                viewModel.toggleVideo(hasCameraPermission = true)
                            }
                        },
                        onSwitchCamera = viewModel::switchCamera,
                        onToggleCommSpeaker = viewModel::toggleCommSpeakerRoute,
                        onOpenMixer = { showSettingsSheet = true },
                        onEnterPip = { enterPipIfInCall() },
                        onHangUp = viewModel::leaveSession,
                    )
                }

                if (showSettingsSheet && !isInPipMode) {
                    StudioSettingsSheet(
                        state = state,
                        onDismiss = { showSettingsSheet = false },
                        onUpdateSettings = viewModel::updateSettings,
                        onListenerGainChange = viewModel::setListenerGain,
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        if (pipReceiverRegistered) {
            try {
                unregisterReceiver(pipActionReceiver)
            } catch (_: Throwable) {
            }
            pipReceiverRegistered = false
        }
        super.onDestroy()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // Android 8-11 auto-enter PiP when user presses Home or switches apps during a call.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            enterPipIfInCall()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipModeState.value = isInPictureInPictureMode
    }

    private fun supportsPip(): Boolean {
        return packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    }

    private fun enterPipIfInCall() {
        if (!supportsPip()) return
        val state = viewModel.uiState.value
        if (state.phase == CallPhase.LOBBY) return
        try {
            enterPictureInPictureMode(buildPipParams(state))
        } catch (_: Throwable) {
        }
    }

    private fun updatePipParams(state: StudioCallState) {
        if (!supportsPip()) return
        try {
            setPictureInPictureParams(buildPipParams(state))
        } catch (_: Throwable) {
        }
    }

    private fun buildPipParams(state: StudioCallState): PictureInPictureParams {
        val inCall = state.phase != CallPhase.LOBBY
        val anyCameraOn = state.remoteVideoActive || state.videoEnabled

        // Compact sleek bar when both cameras are off; portrait video window when any camera is on.
        val aspectRatio = if (anyCameraOn) {
            Rational(3, 4)
        } else {
            Rational(239, 100)
        }

        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(aspectRatio)
            .setActions(if (inCall) buildPipActions(state) else emptyList())

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(inCall)
            builder.setSeamlessResizeEnabled(true)
        }
        return builder.build()
    }

    /**
     * Strictly 3 controls when minimized: Mute, Open/Close Cam, and Hang Up.
     */
    private fun buildPipActions(state: StudioCallState): List<RemoteAction> {
        val muteAction = RemoteAction(
            Icon.createWithResource(
                this,
                if (state.micMuted) R.drawable.ic_pip_mic_off else R.drawable.ic_pip_mic,
            ),
            if (state.micMuted) "Unmute" else "Mute",
            if (state.micMuted) "Unmute microphone" else "Mute microphone",
            pipPendingIntent(ACTION_PIP_TOGGLE_MUTE, REQ_PIP_MUTE),
        )

        val camAction = RemoteAction(
            Icon.createWithResource(
                this,
                if (state.videoEnabled) R.drawable.ic_pip_cam else R.drawable.ic_pip_cam_off,
            ),
            if (state.videoEnabled) "Close Cam" else "Open Cam",
            if (state.videoEnabled) "Turn off camera" else "Open camera",
            pipPendingIntent(ACTION_PIP_TOGGLE_CAMERA, REQ_PIP_CAM),
        )

        val hangUpAction = RemoteAction(
            Icon.createWithResource(this, R.drawable.ic_pip_hangup),
            "Hang Up",
            "End studio call",
            pipPendingIntent(ACTION_PIP_HANG_UP, REQ_PIP_HANGUP),
        )

        return listOf(muteAction, camAction, hangUpAction)
    }

    private fun pipPendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(action).setPackage(packageName)
        return PendingIntent.getBroadcast(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun registerPipReceiver() {
        if (pipReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(ACTION_PIP_TOGGLE_MUTE)
            addAction(ACTION_PIP_TOGGLE_CAMERA)
            addAction(ACTION_PIP_HANG_UP)
        }
        ContextCompat.registerReceiver(
            this,
            pipActionReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        pipReceiverRegistered = true
    }

    private fun hasPermission(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
    }

    companion object {
        private const val ACTION_PIP_TOGGLE_MUTE = "com.purechord.app.PIP_TOGGLE_MUTE"
        private const val ACTION_PIP_TOGGLE_CAMERA = "com.purechord.app.PIP_TOGGLE_CAMERA"
        private const val ACTION_PIP_HANG_UP = "com.purechord.app.PIP_HANG_UP"
        private const val REQ_PIP_MUTE = 101
        private const val REQ_PIP_CAM = 102
        private const val REQ_PIP_HANGUP = 103
    }
}
