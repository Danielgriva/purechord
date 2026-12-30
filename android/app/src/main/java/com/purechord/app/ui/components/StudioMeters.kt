package com.purechord.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.purechord.app.ui.theme.StudioColors

@Composable
fun PureChordMark(
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
) {
    Box(
        modifier = modifier
            .size(size)
            .background(StudioColors.SurfaceElevated, RoundedCornerShape(12.dp))
            .border(1.dp, StudioColors.HairlineStrong, RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(size * 0.56f)) {
            val w = this.size.width
            val h = this.size.height
            val stroke = w * 0.11f
            val heights = listOf(0.32f, 0.66f, 1.0f, 0.66f, 0.32f)
            val colors = listOf(
                Color(0xFFC98A3E),
                StudioColors.Amber,
                StudioColors.Gold,
                StudioColors.Amber,
                Color(0xFFC98A3E),
            )
            val step = w / (heights.size - 1).coerceAtLeast(1)
            heights.forEachIndexed { idx, frac ->
                val x = idx * step
                val barH = h * frac
                val top = (h - barH) / 2f
                drawLine(
                    color = colors[idx],
                    start = Offset(x, top),
                    end = Offset(x, top + barH),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

/**
 * Analog-inspired 18-segment studio VU column meter with green -> amber -> crimson
 * headroom calibration and clipping indicator.
 */
@Composable
fun StudioVuColumn(
    label: String,
    level: Float,
    isClipping: Boolean = false,
    isMuted: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val animatedLevel by animateFloatAsState(
        targetValue = if (isMuted) 0f else level.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 70),
        label = "vu_level",
    )

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .width(54.dp)
                .height(172.dp)
                .background(StudioColors.Surface, RoundedCornerShape(16.dp))
                .border(1.dp, StudioColors.Hairline, RoundedCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp),
            ) {
                val segments = 18
                val gap = 3.dp.toPx()
                val segHeight = (size.height - gap * (segments - 1)) / segments
                val activeCount = (animatedLevel * segments).toInt()

                for (i in 0 until segments) {
                    val segIndexFromBottom = segments - 1 - i
                    val isLit = segIndexFromBottom < activeCount
                    val activeColor = when {
                        segIndexFromBottom >= 15 -> StudioColors.Crimson
                        segIndexFromBottom >= 11 -> StudioColors.Amber
                        else -> StudioColors.LiveGreen
                    }
                    val color = if (isLit) activeColor else Color(0xFF2B2621)
                    val top = i * (segHeight + gap)
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(0f, top),
                        size = Size(size.width, segHeight),
                        cornerRadius = CornerRadius(segHeight / 2f, segHeight / 2f),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = StudioColors.Ivory,
        )

        Spacer(modifier = Modifier.height(4.dp))

        val badgeText = when {
            isMuted -> "MUTED"
            isClipping -> "PEAK"
            animatedLevel > 0.04f -> "SIGNAL"
            else -> "QUIET"
        }
        val badgeColor = when {
            isMuted -> StudioColors.Ash
            isClipping -> StudioColors.Crimson
            animatedLevel > 0.04f -> StudioColors.Amber
            else -> StudioColors.Ash
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(badgeColor, CircleShape),
            )
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelMedium,
                color = badgeColor,
            )
        }
    }
}
