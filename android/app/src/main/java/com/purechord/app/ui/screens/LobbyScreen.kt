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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.purechord.app.model.AudioPreset
import com.purechord.app.model.StudioCallState
import com.purechord.app.ui.components.PureChordMark
import com.purechord.app.ui.theme.StudioColors

@Composable
fun LobbyScreen(
    state: StudioCallState,
    onRoomCodeChange: (String) -> Unit,
    onGenerateCode: () -> Unit,
    onShareRoom: () -> Unit,
    onDisplayNameChange: (String) -> Unit,
    onSelectVideoMode: (Boolean) -> Unit,
    onSelectPreset: (AudioPreset) -> Unit,
    onOpenSettings: () -> Unit,
    onJoinClick: () -> Unit,
) {
    val bgBrush = Brush.verticalGradient(
        colors = listOf(
            StudioColors.Background,
            StudioColors.Background,
            StudioColors.Surface,
        ),
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bgBrush)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        // Top Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PureChordMark(size = 42.dp)
                Column {
                    Text(
                        text = "PureChord",
                        style = MaterialTheme.typography.headlineSmall,
                        color = StudioColors.Ivory,
                    )
                    Text(
                        text = "2-Person Raw Studio Call",
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioColors.Stone,
                    )
                }
            }

            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .size(44.dp)
                    .background(StudioColors.SurfaceElevated, CircleShape)
                    .border(1.dp, StudioColors.HairlineStrong, CircleShape),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = "Studio Audio & Video Quality",
                    tint = StudioColors.Ivory,
                )
            }
        }

        // Concise editorial intro
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Hear the guitar, not a voice filter.",
                style = MaterialTheme.typography.headlineLarge,
                color = StudioColors.Ivory,
            )
            Text(
                text = "Unprocessed 48 kHz Opus Music up to ${state.settings.audioBitrate.label} with hardware noise reduction turned off.",
                style = MaterialTheme.typography.bodyMedium,
                color = StudioColors.Stone,
            )
        }

        // Voice vs Video Mode Switch
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(StudioColors.Surface, RoundedCornerShape(14.dp))
                .border(1.dp, StudioColors.Hairline, RoundedCornerShape(14.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ModeSegment(
                label = "Voice Studio",
                icon = Icons.Rounded.Mic,
                selected = !state.startWithVideo,
                onClick = { onSelectVideoMode(false) },
                modifier = Modifier.weight(1f),
            )
            ModeSegment(
                label = "HD Video + Audio",
                icon = Icons.Rounded.Videocam,
                selected = state.startWithVideo,
                onClick = { onSelectVideoMode(true) },
                modifier = Modifier.weight(1f),
            )
        }

        // Room & Identity Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(StudioColors.Surface, RoundedCornerShape(18.dp))
                .border(1.dp, StudioColors.Hairline, RoundedCornerShape(18.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "PRIVATE ROOM PASSCODE",
                    style = MaterialTheme.typography.labelMedium,
                    color = StudioColors.Stone,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmallActionChip(
                        label = "New",
                        icon = Icons.Rounded.AutoAwesome,
                        onClick = onGenerateCode,
                    )
                    if (state.roomPasscode.trim().length >= 4) {
                        SmallActionChip(
                            label = "Share",
                            icon = Icons.Rounded.Share,
                            onClick = onShareRoom,
                        )
                    }
                }
            }

            OutlinedTextField(
                value = state.roomPasscode,
                onValueChange = onRoomCodeChange,
                placeholder = {
                    Text(
                        text = "Enter a secret code both of you type",
                        color = StudioColors.Ash,
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = StudioColors.Amber,
                    unfocusedBorderColor = StudioColors.HairlineStrong,
                    focusedTextColor = StudioColors.Ivory,
                    unfocusedTextColor = StudioColors.Ivory,
                    cursorColor = StudioColors.Amber,
                    focusedContainerColor = StudioColors.Background,
                    unfocusedContainerColor = StudioColors.Background,
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = state.displayName,
                onValueChange = onDisplayNameChange,
                label = { Text("Your Name", color = StudioColors.Stone) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = StudioColors.Amber,
                    unfocusedBorderColor = StudioColors.HairlineStrong,
                    focusedTextColor = StudioColors.Ivory,
                    unfocusedTextColor = StudioColors.Ivory,
                    cursorColor = StudioColors.Amber,
                    focusedContainerColor = StudioColors.Background,
                    unfocusedContainerColor = StudioColors.Background,
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Audio Preset Picker
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "SOUND PROFILE",
                    style = MaterialTheme.typography.labelMedium,
                    color = StudioColors.Stone,
                )
                Text(
                    text = "${state.settings.audioBitrate.label} · ${state.settings.videoQuality.label}",
                    style = MaterialTheme.typography.labelMedium,
                    color = StudioColors.Amber,
                    modifier = Modifier.clickable(onClick = onOpenSettings),
                )
            }

            AudioPreset.entries.forEach { preset ->
                val selected = state.settings.audioPreset == preset
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(15.dp))
                        .background(if (selected) StudioColors.AmberSoft else StudioColors.Surface)
                        .border(
                            width = 1.dp,
                            color = if (selected) StudioColors.Amber else StudioColors.Hairline,
                            shape = RoundedCornerShape(15.dp),
                        )
                        .clickable { onSelectPreset(preset) }
                        .padding(horizontal = 15.dp, vertical = 13.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = preset.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (selected) StudioColors.Gold else StudioColors.Ivory,
                        )
                        if (preset == AudioPreset.STUDIO_RAW) {
                            Text(
                                text = "BEST FOR GUITAR",
                                style = MaterialTheme.typography.labelMedium,
                                color = StudioColors.Amber,
                            )
                        }
                    }
                    Text(
                        text = preset.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioColors.Stone,
                    )
                }
            }
        }

        // Hardware Readiness Strip
        val hw = state.hardware
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(StudioColors.SurfaceElevated, RoundedCornerShape(14.dp))
                .border(1.dp, StudioColors.Hairline, RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = if (hw.headphonesConnected) Icons.Rounded.Headphones else Icons.AutoMirrored.Rounded.VolumeUp,
                contentDescription = null,
                tint = if (hw.headphonesConnected) StudioColors.LiveGreen else StudioColors.Amber,
                modifier = Modifier.size(20.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                val micStatus = if (hw.unprocessedSupported) "UNPROCESSED Raw Mic Ready" else "Wide Camcorder Mic Ready"
                Text(
                    text = "${hw.connectedOutputName} · $micStatus",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = StudioColors.Ivory,
                )
                Text(
                    text = if (hw.headphonesConnected) {
                        "Headphones detected — Studio Raw has zero echo feedback."
                    } else if (state.settings.audioPreset == AudioPreset.STUDIO_RAW) {
                        "Tip: Plug in earphones in Studio Raw, or switch to Acoustic Safe for speaker."
                    } else {
                        "Speaker-safe echo cancellation active; noise reduction stays off in Acoustic Safe."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioColors.Stone,
                )
            }
        }

        if (!state.errorMessage.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioColors.CrimsonSoft, RoundedCornerShape(12.dp))
                    .border(1.dp, StudioColors.Crimson, RoundedCornerShape(12.dp))
                    .padding(12.dp),
            ) {
                Text(
                    text = state.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioColors.Ivory,
                )
            }
        }

        // Primary CTA
        Button(
            onClick = onJoinClick,
            enabled = state.roomPasscode.trim().length >= 4,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = StudioColors.Amber,
                contentColor = StudioColors.DarkOnAmber,
                disabledContainerColor = StudioColors.SurfacePressed,
                disabledContentColor = StudioColors.Ash,
            ),
        ) {
            Text(
                text = if (state.startWithVideo) "Enter HD Video Studio" else "Enter Voice Studio",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun ModeSegment(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) StudioColors.SurfaceElevated else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp, horizontal = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) StudioColors.Amber else StudioColors.Stone,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = if (selected) StudioColors.Ivory else StudioColors.Stone,
        )
    }
}

@Composable
private fun SmallActionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(StudioColors.SurfaceElevated)
            .border(1.dp, StudioColors.HairlineStrong, RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = StudioColors.Amber,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = StudioColors.Ivory,
        )
    }
}
