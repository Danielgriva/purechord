package com.purechord.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.purechord.app.model.AudioPreset
import com.purechord.app.model.CallPhase
import com.purechord.app.model.StudioCallState
import com.purechord.app.ui.components.StudioVuColumn
import com.purechord.app.ui.theme.StudioColors
import org.webrtc.EglBase
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoSink

@Composable
fun CallScreen(
    state: StudioCallState,
    eglBaseContext: EglBase.Context,
    onAttachLocalSink: (VideoSink?) -> Unit,
    onAttachRemoteSink: (VideoSink?) -> Unit,
    onToggleMute: () -> Unit,
    onToggleVideo: () -> Unit,
    onSwitchCamera: () -> Unit,
    onToggleCommSpeaker: () -> Unit,
    onOpenMixer: () -> Unit,
    onHangUp: () -> Unit,
) {
    var fillRemoteVideo by remember { mutableStateOf(true) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioColors.Background),
    ) {
        // Full-bleed Remote Video Layer (when partner video is live)
        if (state.remoteVideoActive) {
            WebRtcVideoSurface(
                eglBaseContext = eglBaseContext,
                mirror = false,
                scalingType = if (fillRemoteVideo) {
                    RendererCommon.ScalingType.SCALE_ASPECT_FILL
                } else {
                    RendererCommon.ScalingType.SCALE_ASPECT_FIT
                },
                zOrderMediaOverlay = false,
                onAttach = onAttachRemoteSink,
                modifier = Modifier
                    .fillMaxSize()
                    .clickable { fillRemoteVideo = !fillRemoteVideo },
            )

            // Subtle readability scrims over full-bleed video
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xC812100E), Color.Transparent),
                        ),
                    ),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color(0xDC12100E)),
                        ),
                    ),
            )
        } else {
            // Audio Studio Stage
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = state.remoteName,
                    style = MaterialTheme.typography.headlineLarge,
                    color = StudioColors.Ivory,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = when (state.phase) {
                        CallPhase.CONNECTED -> formatElapsed(state.elapsedSeconds)
                        CallPhase.WAITING_FOR_PARTNER -> "Waiting in room \"${state.roomPasscode}\""
                        CallPhase.NEGOTIATING -> "Locking 48 kHz studio stream…"
                        CallPhase.RECONNECTING -> "Reconnecting…"
                        else -> "Connecting to studio…"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (state.phase == CallPhase.CONNECTED) StudioColors.LiveGreen else StudioColors.Stone,
                )

                Spacer(modifier = Modifier.height(36.dp))

                // Dual Real-Time Analog VU Meters
                Row(
                    horizontalArrangement = Arrangement.spacedBy(36.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StudioVuColumn(
                        label = "Your Mic",
                        level = state.localAudioLevel,
                        isClipping = state.localClipping,
                        isMuted = state.micMuted,
                    )
                    StudioVuColumn(
                        label = state.remoteName.take(12),
                        level = state.remoteAudioLevel,
                        isClipping = false,
                        isMuted = state.remoteMicMuted,
                    )
                }

                Spacer(modifier = Modifier.height(28.dp))

                // Active Studio Spec Readout
                val t = state.telemetry
                val activeKbps = maxOf(t.audioSendKbps, t.audioRecvKbps)
                val bitrateText = if (activeKbps > 0) "$activeKbps kbps" else state.settings.audioBitrate.label
                val rttText = t.rttMs?.let { " · $it ms" } ?: ""
                Box(
                    modifier = Modifier
                        .background(StudioColors.Surface, RoundedCornerShape(999.dp))
                        .border(1.dp, StudioColors.Hairline, RoundedCornerShape(999.dp))
                        .clickable(onClick = onOpenMixer)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = "${t.audioCodec} · $bitrateText$rttText · ${t.connectionPath}",
                        style = MaterialTheme.typography.labelMedium,
                        color = StudioColors.Stone,
                    )
                }
            }
        }

        // Top Bar (Status, Preset, Telemetry)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .background(Color(0xB81B1815), RoundedCornerShape(999.dp))
                        .border(1.dp, StudioColors.HairlineStrong, RoundedCornerShape(999.dp))
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(
                                if (state.phase == CallPhase.CONNECTED) StudioColors.LiveGreen else StudioColors.Amber,
                                CircleShape,
                            ),
                    )
                    Text(
                        text = state.settings.audioPreset.shortLabel,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = StudioColors.Ivory,
                    )
                    if (state.phase == CallPhase.CONNECTED) {
                        Text(
                            text = formatElapsed(state.elapsedSeconds),
                            style = MaterialTheme.typography.labelMedium,
                            color = StudioColors.Stone,
                        )
                    }
                }

                // Live Audio Bitrate Pill (always visible even over video)
                val t = state.telemetry
                val rate = if (t.audioSendKbps > 0) "${t.audioSendKbps} kbps" else state.settings.audioBitrate.label
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xB81B1815))
                        .border(1.dp, StudioColors.HairlineStrong, RoundedCornerShape(999.dp))
                        .clickable(onClick = onOpenMixer)
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = rate,
                        style = MaterialTheme.typography.labelMedium,
                        color = StudioColors.Amber,
                    )
                    if (state.remoteVideoActive && t.videoResolution.isNotEmpty()) {
                        Text(
                            text = "· ${t.videoResolution}",
                            style = MaterialTheme.typography.labelMedium,
                            color = StudioColors.Stone,
                        )
                    }
                }
            }

            // Contextual status or headphone notice
            val notice = state.statusBanner ?: if (
                state.settings.audioPreset == AudioPreset.STUDIO_RAW &&
                !state.hardware.headphonesConnected &&
                state.phase == CallPhase.CONNECTED
            ) {
                "Using speaker in Studio Raw — plug in earphones or tap Mixer -> Acoustic Safe if you hear echo."
            } else {
                null
            }

            if (notice != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xCC24201C), RoundedCornerShape(12.dp))
                        .border(1.dp, StudioColors.HairlineStrong, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                ) {
                    Text(
                        text = notice,
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioColors.Gold,
                    )
                }
            }
        }

        // Local Camera PiP Preview
        if (state.videoEnabled) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 16.dp, bottom = 108.dp)
                    .width(116.dp)
                    .height(162.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.5.dp, StudioColors.HairlineStrong, RoundedCornerShape(16.dp))
                    .background(Color.Black),
            ) {
                WebRtcVideoSurface(
                    eglBaseContext = eglBaseContext,
                    mirror = state.usingFrontCamera,
                    scalingType = RendererCommon.ScalingType.SCALE_ASPECT_FILL,
                    zOrderMediaOverlay = true,
                    onAttach = onAttachLocalSink,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        // Bottom Studio Control Dock
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 18.dp)
                .fillMaxWidth()
                .background(Color(0xE61B1815), RoundedCornerShape(26.dp))
                .border(1.dp, StudioColors.HairlineStrong, RoundedCornerShape(26.dp))
                .padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DockButton(
                icon = if (state.micMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                contentDescription = if (state.micMuted) "Unmute Mic" else "Mute Mic",
                active = state.micMuted,
                onClick = onToggleMute,
            )

            DockButton(
                icon = if (state.videoEnabled) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                contentDescription = if (state.videoEnabled) "Turn Video Off" else "Turn Video On",
                active = state.videoEnabled,
                onClick = onToggleVideo,
            )

            if (state.videoEnabled) {
                DockButton(
                    icon = Icons.Rounded.Cameraswitch,
                    contentDescription = "Flip Camera",
                    active = false,
                    onClick = onSwitchCamera,
                )
            } else {
                val routeIcon = when {
                    state.hardware.headphonesConnected -> Icons.Rounded.Headphones
                    state.settings.audioPreset.preferHiFiMediaPath && state.settings.hiFiMediaPlayback -> Icons.Rounded.VolumeUp
                    state.settings.useSpeakerphoneInCommMode -> Icons.Rounded.VolumeUp
                    else -> Icons.Rounded.PhoneInTalk
                }
                DockButton(
                    icon = routeIcon,
                    contentDescription = "Audio Output Route",
                    active = state.hardware.headphonesConnected,
                    onClick = onToggleCommSpeaker,
                )
            }

            DockButton(
                icon = Icons.Rounded.Tune,
                contentDescription = "Studio Mixer",
                active = false,
                onClick = onOpenMixer,
            )

            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(StudioColors.Crimson)
                    .clickable(onClick = onHangUp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.CallEnd,
                    contentDescription = "End Call",
                    tint = Color.White,
                    modifier = Modifier.size(26.dp),
                )
            }
        }
    }
}

@Composable
private fun DockButton(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    val bg = if (active) StudioColors.AmberSoft else StudioColors.SurfaceElevated
    val border = if (active) StudioColors.Amber else StudioColors.Hairline
    val tint = if (active) StudioColors.Amber else StudioColors.Ivory
    Box(
        modifier = Modifier
            .size(50.dp)
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, border, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(23.dp),
        )
    }
}

@Composable
private fun WebRtcVideoSurface(
    eglBaseContext: EglBase.Context,
    mirror: Boolean,
    scalingType: RendererCommon.ScalingType,
    zOrderMediaOverlay: Boolean,
    onAttach: (VideoSink?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var rendererRef by remember { mutableStateOf<SurfaceViewRenderer?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            onAttach(null)
            try {
                rendererRef?.release()
            } catch (_: Throwable) {
            }
            rendererRef = null
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            SurfaceViewRenderer(ctx).apply {
                init(eglBaseContext, null)
                setEnableHardwareScaler(true)
                setMirror(mirror)
                setScalingType(scalingType)
                setZOrderMediaOverlay(zOrderMediaOverlay)
                rendererRef = this
                onAttach(this)
            }
        },
        update = { view ->
            view.setMirror(mirror)
            view.setScalingType(scalingType)
        },
    )
}

private fun formatElapsed(seconds: Long): String {
    val hrs = seconds / 3600
    val mins = (seconds % 3600) / 60
    val secs = seconds % 60
    return if (hrs > 0) {
        "%d:%02d:%02d".format(hrs, mins, secs)
    } else {
        "%02d:%02d".format(mins, secs)
    }
}
