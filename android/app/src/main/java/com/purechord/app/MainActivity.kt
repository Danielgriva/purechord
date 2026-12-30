package com.purechord.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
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
import com.purechord.app.ui.components.StudioSettingsSheet
import com.purechord.app.ui.screens.CallScreen
import com.purechord.app.ui.screens.LobbyScreen
import com.purechord.app.ui.theme.PureChordTheme

class MainActivity : ComponentActivity() {

    private val viewModel: PureChordViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )

        setContent {
            PureChordTheme {
                val context = LocalContext.current
                val state by viewModel.uiState.collectAsStateWithLifecycle()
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
                        onAttachLocalSink = viewModel::attachLocalVideoSink,
                        onAttachRemoteSink = viewModel::attachRemoteVideoSink,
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
                        onHangUp = viewModel::leaveSession,
                    )
                }

                if (showSettingsSheet) {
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

    private fun hasPermission(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
    }
}
