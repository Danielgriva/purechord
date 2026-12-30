package com.purechord.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.purechord.app.model.AudioBitrate
import com.purechord.app.model.AudioPreset
import com.purechord.app.model.CallPhase
import com.purechord.app.model.MicSourceOption
import com.purechord.app.model.StudioCallState
import com.purechord.app.model.StudioSettings
import com.purechord.app.model.VideoQuality
import com.purechord.app.ui.theme.StudioColors
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StudioSettingsSheet(
    state: StudioCallState,
    onDismiss: () -> Unit,
    onUpdateSettings: ((StudioSettings) -> StudioSettings) -> Unit,
    onListenerGainChange: (Float) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val inCall = state.phase != CallPhase.LOBBY
    val settings = state.settings

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StudioColors.Surface,
        contentColor = StudioColors.Ivory,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 8.dp)
                    .height(4.dp)
                    .fillMaxWidth(0.12f)
                    .clip(RoundedCornerShape(99.dp))
                    .background(StudioColors.HairlineStrong),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (inCall) "Studio Mixer & Quality" else "Studio Quality Settings",
                    style = MaterialTheme.typography.headlineSmall,
                    color = StudioColors.Ivory,
                )
                Text(
                    text = "Engineered for acoustic instruments, live vocals, and crisp HD video.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioColors.Stone,
                )
            }

            if (inCall) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(StudioColors.SurfaceElevated, RoundedCornerShape(14.dp))
                        .border(1.dp, StudioColors.Hairline, RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Partner Volume Boost",
                            style = MaterialTheme.typography.titleMedium,
                            color = StudioColors.Ivory,
                        )
                        Text(
                            text = "${(state.listenerGain * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = StudioColors.Amber,
                        )
                    }
                    Text(
                        text = "Boost quiet acoustic guitar cleanly up to 300% without adding noise suppression.",
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioColors.Stone,
                    )
                    Slider(
                        value = state.listenerGain,
                        onValueChange = onListenerGainChange,
                        valueRange = 0f..3.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = StudioColors.Amber,
                            activeTrackColor = StudioColors.Amber,
                            inactiveTrackColor = StudioColors.HairlineStrong,
                        ),
                    )
                }
            }

            // Audio Preset
            SectionLabel("AUDIO PROCESSING PRESET")
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AudioPreset.entries.forEach { preset ->
                    val selected = settings.audioPreset == preset
                    SelectableCard(
                        title = preset.title,
                        subtitle = preset.subtitle,
                        selected = selected,
                        onClick = { onUpdateSettings { it.copy(audioPreset = preset) } },
                    )
                }
            }

            // Opus Bitrate
            SectionLabel("OPUS FULLBAND BITRATE (48 kHz)")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AudioBitrate.entries.forEach { rate ->
                    ChoicePill(
                        label = rate.label,
                        selected = settings.audioBitrate == rate,
                        onClick = { onUpdateSettings { it.copy(audioBitrate = rate) } },
                    )
                }
            }
            Text(
                text = settings.audioBitrate.detail,
                style = MaterialTheme.typography.bodySmall,
                color = StudioColors.Stone,
            )

            // Microphone Capture Source
            SectionLabel("ANDROID MICROPHONE SOURCE")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MicSourceOption.entries.forEach { src ->
                    ChoicePill(
                        label = src.label,
                        selected = settings.micSource == src,
                        onClick = { onUpdateSettings { it.copy(micSource = src) } },
                    )
                }
            }
            Text(
                text = settings.micSource.detail,
                style = MaterialTheme.typography.bodySmall,
                color = StudioColors.Stone,
            )

            // Video Quality
            SectionLabel("HD VIDEO QUALITY (AUDIO ALWAYS PRIORITIZED)")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                VideoQuality.entries.forEach { q ->
                    ChoicePill(
                        label = q.label,
                        selected = settings.videoQuality == q,
                        onClick = { onUpdateSettings { it.copy(videoQuality = q) } },
                    )
                }
            }

            HorizontalDivider(color = StudioColors.Hairline)

            // Pro Toggles
            ToggleRow(
                title = "Stereo Audio Pipeline",
                subtitle = "Uses stereo Opus & stereo mic capture when phone hardware supports it.",
                checked = settings.stereoEnabled,
                onCheckedChange = { checked -> onUpdateSettings { it.copy(stereoEnabled = checked) } },
            )

            ToggleRow(
                title = "Constant Bitrate (CBR)",
                subtitle = "Keeps Opus bitrate locked during soft fingerpicking & quiet chords.",
                checked = settings.constantBitrate,
                onCheckedChange = { checked -> onUpdateSettings { it.copy(constantBitrate = checked) } },
            )

            ToggleRow(
                title = "Hi-Fi Media Playback (48 kHz)",
                subtitle = "Plays through full-range media path (keeps Bluetooth in A2DP instead of muffled call mode).",
                checked = settings.hiFiMediaPlayback,
                onCheckedChange = { checked -> onUpdateSettings { it.copy(hiFiMediaPlayback = checked) } },
            )

            if (inCall) {
                HorizontalDivider(color = StudioColors.Hairline)
                SectionLabel("LIVE STUDIO TELEMETRY")
                val t = state.telemetry
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(StudioColors.Background, RoundedCornerShape(14.dp))
                        .border(1.dp, StudioColors.Hairline, RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TelemetryRow("Audio Codec", t.audioCodec)
                    TelemetryRow("Audio Send / Recv", "${t.audioSendKbps} / ${t.audioRecvKbps} kbps")
                    if (t.videoSendKbps > 0 || t.videoRecvKbps > 0) {
                        val resStr = if (t.videoResolution.isNotEmpty()) "${t.videoResolution} @ ${t.videoFps} fps" else "Active"
                        TelemetryRow("Video Stream", "$resStr (${t.videoSendKbps}/${t.videoRecvKbps} kbps)")
                    }
                    TelemetryRow("Active Mic Path", state.activeMicSourceLabel)
                    TelemetryRow("Input Channels", if (state.stereoInputActive) "Stereo (2 ch)" else "Mono (1 ch -> Stereo Opus)")
                    TelemetryRow("Network Path", t.connectionPath)
                    TelemetryRow("Latency / Jitter", "${t.rttMs ?: "—"} ms / ${t.jitterMs ?: "—"} ms")
                    TelemetryRow("Packet Loss", "${"%.1f".format(t.packetLossPct)}%")
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = StudioColors.Stone,
    )
}

@Composable
private fun SelectableCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val bg = if (selected) StudioColors.AmberSoft else StudioColors.SurfaceElevated
    val border = if (selected) StudioColors.Amber else StudioColors.Hairline
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = if (selected) StudioColors.Gold else StudioColors.Ivory,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = StudioColors.Stone,
        )
    }
}

@Composable
private fun ChoicePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val bg = if (selected) StudioColors.Amber else StudioColors.SurfaceElevated
    val fg = if (selected) StudioColors.DarkOnAmber else StudioColors.Ivory
    val border = if (selected) StudioColors.Amber else StudioColors.HairlineStrong
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = fg,
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.titleMedium, color = StudioColors.Ivory)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = StudioColors.Stone)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = StudioColors.DarkOnAmber,
                checkedTrackColor = StudioColors.Amber,
                uncheckedThumbColor = StudioColors.Stone,
                uncheckedTrackColor = StudioColors.SurfacePressed,
            ),
        )
    }
}

@Composable
private fun TelemetryRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = StudioColors.Stone)
        Text(text = value, style = MaterialTheme.typography.labelMedium, color = StudioColors.Ivory)
    }
}
