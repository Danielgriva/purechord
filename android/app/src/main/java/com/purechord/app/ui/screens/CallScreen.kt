package com.purechord.app.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
    isInPipMode: Boolean,
    onAttachLocalSink: (VideoSink) -> Unit,
    onDetachLocalSink: (VideoSink) -> Unit,
    onAttachRemoteSink: (VideoSink) -> Unit,
    onDetachRemoteSink: (VideoSink) -> Unit,
    onToggleMute: () -> Unit,
    onToggleVideo: () -> Unit,
    onSwitchCamera: () -> Unit,
    onToggleCommSpeaker: () -> Unit,
    onOpenMixer: () -> Unit,
    onEnterPip: () -> Unit,
    onHangUp: () -> Unit,
) {
    if (isInPipMode) {
        PipCallContent(
            state = state,
            eglBaseContext = eglBaseContext,
            onAttachLocalSink = onAttachLocalSink,
            onDetachLocalSink = onDetachLocalSink,
            onAttachRemoteSink = onAttachRemoteSink,
            onDetachRemoteSink = onDetachRemoteSink,
        )
        return
    }

    var fillVideo by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // 1. Dedicated Top Studio Bar (strictly above video stage)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .background(StudioColors.Surface, RoundedCornerShape(999.dp))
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

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val t = state.telemetry
                    val rate = if (t.audioSendKbps > 0) "${t.audioSendKbps} kbps" else state.settings.audioBitrate.label
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(StudioColors.Surface)
                            .border(1.dp, StudioColors.HairlineStrong, RoundedCornerShape(999.dp))
                            .clickable(onClick = onOpenMixer)
                            .padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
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

                    // 1-Tap Minimize into Picture-in-Picture
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(StudioColors.Surface)
                            .border(1.dp, StudioColors.HairlineStrong, CircleShape)
                            .clickable(onClick = onEnterPip),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PictureInPictureAlt,
                            contentDescription = "Minimize Call",
                            tint = StudioColors.Ivory,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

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
                        .background(StudioColors.SurfaceElevated, RoundedCornerShape(12.dp))
                        .border(1.dp, StudioColors.HairlineStrong, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = notice,
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioColors.Gold,
                    )
                }
            }
        }

        // 2. Dedicated Video / Audio Stage strictly ABOVE the bottom dock (ZERO overlap)
        val hasAnyVideo = state.remoteVideoActive || state.videoEnabled
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = if (hasAnyVideo) 10.dp else 0.dp),
            contentAlignment = Alignment.Center,
        ) {
            when {
                state.remoteVideoActive -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.Black)
                            .border(1.dp, StudioColors.Hairline, RoundedCornerShape(18.dp)),
                    ) {
                        WebRtcVideoSurface(
                            eglBaseContext = eglBaseContext,
                            mirror = false,
                            scalingType = if (fillVideo) {
                                RendererCommon.ScalingType.SCALE_ASPECT_FILL
                            } else {
                                RendererCommon.ScalingType.SCALE_ASPECT_FIT
                            },
                            zOrderMediaOverlay = false,
                            onAttach = onAttachRemoteSink,
                            onDetach = onDetachRemoteSink,
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable { fillVideo = !fillVideo },
                        )

                        // Fit/Fill toggle badge cleanly tucked at top-left
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(10.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color(0xA612100E))
                                .border(1.dp, StudioColors.HairlineStrong, RoundedCornerShape(999.dp))
                                .clickable { fillVideo = !fillVideo }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AspectRatio,
                                contentDescription = "Toggle Video Fit",
                                tint = StudioColors.Ivory,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = if (fillVideo) "Fill" else "Full Frame",
                                style = MaterialTheme.typography.labelMedium,
                                color = StudioColors.Ivory,
                            )
                        }

                        // Local camera corner preview at top-right (never covers bottom guitar hands)
                        if (state.videoEnabled) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(10.dp)
                                    .width(104.dp)
                                    .height(144.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .border(1.5.dp, StudioColors.HairlineStrong, RoundedCornerShape(14.dp))
                                    .background(Color.Black),
                            ) {
                                WebRtcVideoSurface(
                                    eglBaseContext = eglBaseContext,
                                    mirror = state.usingFrontCamera,
                                    scalingType = RendererCommon.ScalingType.SCALE_ASPECT_FILL,
                                    zOrderMediaOverlay = true,
                                    onAttach = onAttachLocalSink,
                                    onDetach = onDetachLocalSink,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                }

                state.videoEnabled -> {
                    // Only local camera is on: display full stage clearly ABOVE the bottom dock
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.Black)
                            .border(1.dp, StudioColors.Hairline, RoundedCornerShape(18.dp)),
                    ) {
                        WebRtcVideoSurface(
                            eglBaseContext = eglBaseContext,
                            mirror = state.usingFrontCamera,
                            scalingType = if (fillVideo) {
                                RendererCommon.ScalingType.SCALE_ASPECT_FILL
                            } else {
                                RendererCommon.ScalingType.SCALE_ASPECT_FIT
                            },
                            zOrderMediaOverlay = false,
                            onAttach = onAttachLocalSink,
                            onDetach = onDetachLocalSink,
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable { fillVideo = !fillVideo },
                        )

                        Row(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(10.dp)
                                .background(Color(0xB312100E), RoundedCornerShape(999.dp))
                                .border(1.dp, StudioColors.HairlineStrong, RoundedCornerShape(999.dp))
                                .padding(horizontal = 11.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .background(
                                        if (state.remoteAudioLevel > 0.05f) StudioColors.LiveGreen else StudioColors.Amber,
                                        CircleShape,
                                    ),
                            )
                            Text(
                                text = "Your Camera · ${state.remoteName} Audio",
                                style = MaterialTheme.typography.bodySmall,
                                color = StudioColors.Ivory,
                            )
                        }
                    }
                }

                else -> {
                    // Both cameras off: serene analog VU studio stage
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

                        Spacer(modifier = Modifier.height(34.dp))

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

                        Spacer(modifier = Modifier.height(26.dp))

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
            }
        }

        // 3. Dedicated Bottom Control Dock (strictly below the stage — NEVER covers video!)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .background(StudioColors.Surface, RoundedCornerShape(24.dp))
                .border(1.dp, StudioColors.HairlineStrong, RoundedCornerShape(24.dp))
                .padding(horizontal = 10.dp, vertical = 10.dp),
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
                    state.settings.audioPreset.preferHiFiMediaPath && state.settings.hiFiMediaPlayback -> Icons.AutoMirrored.Rounded.VolumeUp
                    state.settings.useSpeakerphoneInCommMode -> Icons.AutoMirrored.Rounded.VolumeUp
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
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(StudioColors.Crimson)
                    .clickable(onClick = onHangUp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.CallEnd,
                    contentDescription = "End Call",
                    tint = Color.White,
                    modifier = Modifier.size(25.dp),
                )
            }
        }
    }
}

/**
 * Minimized Picture-in-Picture content shown while using other apps.
 * - Shows live video whenever either peer has camera ON.
 * - Shrinks into a sleek compact audio strip when both cameras are OFF.
 * - Native Android PiP RemoteActions provide the exact 3 controls: Mute, Open Cam, Hang Up.
 */
@Composable
private fun PipCallContent(
    state: StudioCallState,
    eglBaseContext: EglBase.Context,
    onAttachLocalSink: (VideoSink) -> Unit,
    onDetachLocalSink: (VideoSink) -> Unit,
    onAttachRemoteSink: (VideoSink) -> Unit,
    onDetachRemoteSink: (VideoSink) -> Unit,
) {
    when {
        state.remoteVideoActive -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
            ) {
                WebRtcVideoSurface(
                    eglBaseContext = eglBaseContext,
                    mirror = false,
                    scalingType = RendererCommon.ScalingType.SCALE_ASPECT_FILL,
                    zOrderMediaOverlay = false,
                    onAttach = onAttachRemoteSink,
                    onDetach = onDetachRemoteSink,
                    modifier = Modifier.fillMaxSize(),
                )
                if (state.micMuted) {
                    PipMicroBadge(
                        text = "MUTED",
                        color = StudioColors.Amber,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp),
                    )
                }
            }
        }

        state.videoEnabled -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
            ) {
                WebRtcVideoSurface(
                    eglBaseContext = eglBaseContext,
                    mirror = state.usingFrontCamera,
                    scalingType = RendererCommon.ScalingType.SCALE_ASPECT_FILL,
                    zOrderMediaOverlay = false,
                    onAttach = onAttachLocalSink,
                    onDetach = onDetachLocalSink,
                    modifier = Modifier.fillMaxSize(),
                )
                PipMicroBadge(
                    text = if (state.micMuted) "MUTED" else "LIVE",
                    color = if (state.micMuted) StudioColors.Amber else StudioColors.LiveGreen,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp),
                )
            }
        }

        else -> {
            // Compact mini studio audio pill when both cameras are OFF
            val activeLevel = maxOf(
                if (state.micMuted) 0f else state.localAudioLevel,
                state.remoteAudioLevel,
            )
            val smoothLevel by animateFloatAsState(
                targetValue = activeLevel.coerceIn(0f, 1f),
                animationSpec = tween(durationMillis = 80),
                label = "pip_audio",
            )

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .background(StudioColors.Surface)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .background(
                                if (state.micMuted) StudioColors.Amber
                                else if (state.phase == CallPhase.CONNECTED) StudioColors.LiveGreen
                                else StudioColors.Amber,
                                CircleShape,
                            ),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.remoteName,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = StudioColors.Ivory,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (state.micMuted) {
                                "Muted · ${formatElapsed(state.elapsedSeconds)}"
                            } else if (state.phase == CallPhase.CONNECTED) {
                                formatElapsed(state.elapsedSeconds)
                            } else {
                                "Waiting…"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = StudioColors.Stone,
                            maxLines = 1,
                        )
                    }
                }

                // Compact live 5-bar studio waveform visualizer
                Canvas(
                    modifier = Modifier
                        .width(34.dp)
                        .height(22.dp),
                ) {
                    val weights = listOf(0.45f, 0.85f, 1.0f, 0.8f, 0.5f)
                    val step = size.width / (weights.size - 1)
                    val stroke = 3.dp.toPx()
                    weights.forEachIndexed { idx, w ->
                        val frac = (0.22f + smoothLevel * 0.78f * w).coerceIn(0.2f, 1f)
                        val barH = size.height * frac
                        val x = idx * step
                        val yTop = (size.height - barH) / 2f
                        drawLine(
                            color = if (state.micMuted) StudioColors.Ash else StudioColors.Amber,
                            start = Offset(x, yTop),
                            end = Offset(x, yTop + barH),
                            strokeWidth = stroke,
                            cap = StrokeCap.Round,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PipMicroBadge(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .background(Color(0xB812100E), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = color,
        )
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
            .size(48.dp)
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
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun WebRtcVideoSurface(
    eglBaseContext: EglBase.Context,
    mirror: Boolean,
    scalingType: RendererCommon.ScalingType,
    zOrderMediaOverlay: Boolean,
    onAttach: (VideoSink) -> Unit,
    onDetach: (VideoSink) -> Unit,
    modifier: Modifier = Modifier,
) {
    var rendererRef by remember { mutableStateOf<SurfaceViewRenderer?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            val view = rendererRef
            if (view != null) {
                onDetach(view)
                try {
                    view.release()
                } catch (_: Throwable) {
                }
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
