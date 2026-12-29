package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.MailOutline
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Summarize
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.data.OutputMode
import com.example.data.WritingTone
import kotlin.math.sin

fun OutputMode.icon(): ImageVector = when (this) {
    OutputMode.AUTO -> Icons.Rounded.AutoAwesome
    OutputMode.CLEAN_NOTE -> Icons.Rounded.Description
    OutputMode.ACTION_ITEMS -> Icons.Rounded.Checklist
    OutputMode.EMAIL -> Icons.Rounded.MailOutline
    OutputMode.MESSAGE -> Icons.Rounded.ChatBubbleOutline
    OutputMode.SUMMARY -> Icons.Rounded.Summarize
    OutputMode.JOURNAL -> Icons.Rounded.Book
}

@Composable
fun DivulgeLogoMark(
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    neutralColor: Color = MaterialTheme.colorScheme.onBackground
) {
    Canvas(modifier = modifier) {
        val barCount = 5
        val heights = listOf(0.42f, 0.72f, 1.0f, 0.68f, 0.38f)
        val totalGapRatio = 0.44f
        val barWidth = size.width * (1f - totalGapRatio) / barCount
        val gap = size.width * totalGapRatio / (barCount - 1)
        val corner = CornerRadius(barWidth / 2f, barWidth / 2f)

        heights.forEachIndexed { index, ratio ->
            val h = size.height * ratio
            val top = (size.height - h) / 2f
            val left = index * (barWidth + gap)
            drawRoundRect(
                color = if (index < 3) accentColor else neutralColor,
                topLeft = Offset(left, top),
                size = Size(barWidth, h),
                cornerRadius = corner
            )
        }
    }
}

@Composable
fun ModePillRow(
    selectedMode: OutputMode,
    onSelect: (OutputMode) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 20.dp)
    ) {
        items(OutputMode.entries) { mode ->
            val selected = mode == selectedMode
            FilterChip(
                selected = selected,
                onClick = { onSelect(mode) },
                modifier = Modifier
                    .height(48.dp)
                    .testTag("mode_chip_${mode.name.lowercase()}"),
                shape = RoundedCornerShape(14.dp),
                leadingIcon = {
                    Icon(
                        imageVector = mode.icon(),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                },
                label = {
                    Text(
                        text = mode.shortLabel,
                        style = MaterialTheme.typography.labelLarge
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    iconColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = selected,
                    borderColor = MaterialTheme.colorScheme.outlineVariant,
                    selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                )
            )
        }
    }
}

@Composable
fun TonePillRow(
    selectedTone: WritingTone,
    onSelect: (WritingTone) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp)
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = contentPadding
    ) {
        items(WritingTone.entries) { tone ->
            val selected = tone == selectedTone
            FilterChip(
                selected = selected,
                onClick = { onSelect(tone) },
                modifier = Modifier
                    .height(48.dp)
                    .testTag("tone_chip_${tone.name.lowercase()}"),
                shape = RoundedCornerShape(24.dp),
                label = {
                    Text(
                        text = tone.label,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium)
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    containerColor = Color.Transparent,
                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = selected,
                    borderColor = MaterialTheme.colorScheme.outlineVariant,
                    selectedBorderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)
                )
            )
        }
    }
}

@Composable
fun LiveWaveformCanvas(
    waveform: List<Float>,
    isRecording: Boolean,
    isProcessing: Boolean,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "wave_anim")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isProcessing) 1100 else 2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val idleBar = MaterialTheme.colorScheme.outline

    Canvas(modifier = modifier) {
        val count = waveform.size.coerceAtLeast(24)
        val spacingRatio = 0.48f
        val barWidth = (size.width * (1f - spacingRatio)) / count
        val gap = (size.width * spacingRatio) / (count - 1).coerceAtLeast(1)
        val corner = CornerRadius(barWidth / 2f, barWidth / 2f)

        for (i in 0 until count) {
            val normalizedPos = i.toFloat() / (count - 1).coerceAtLeast(1)
            val edgeEnvelope = sin(normalizedPos * Math.PI).toFloat().coerceAtLeast(0.18f)
            val amp = when {
                isRecording -> (waveform.getOrElse(i) { 0.08f } * (0.6f + 0.4f * edgeEnvelope))
                    .coerceIn(0.08f, 1f)
                isProcessing -> (0.22f + 0.55f * ((sin(phase + i * 0.42f) + 1f) * 0.5f) * edgeEnvelope)
                    .coerceIn(0.12f, 0.9f)
                else -> (0.12f + 0.22f * ((sin(phase + i * 0.35f) + 1f) * 0.5f) * edgeEnvelope)
                    .coerceIn(0.08f, 0.4f)
            }
            val barHeight = (size.height * amp).coerceAtLeast(6f)
            val left = i * (barWidth + gap)
            val top = (size.height - barHeight) / 2f
            val color = when {
                isRecording -> primary.copy(alpha = (0.45f + amp * 0.55f).coerceIn(0.35f, 1f))
                isProcessing -> secondary.copy(alpha = (0.4f + amp * 0.6f).coerceIn(0.35f, 1f))
                else -> idleBar.copy(alpha = 0.45f + edgeEnvelope * 0.35f)
            }
            drawRoundRect(
                color = color,
                topLeft = Offset(left, top),
                size = Size(barWidth, barHeight),
                cornerRadius = corner
            )
        }
    }
}

@Composable
fun IntentBadge(
    label: String,
    modifier: Modifier = Modifier,
    emphasized: Boolean = true
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = if (emphasized) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (emphasized) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (emphasized) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(12.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (emphasized) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

@Composable
fun ActionItemsList(
    items: List<String>,
    checkedIndices: Set<Int>,
    onToggle: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items.forEachIndexed { index, item ->
            val checked = index in checkedIndices
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggle(index) }
                    .padding(vertical = 10.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = if (checked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = if (checked) "Completed" else "Pending",
                    tint = if (checked) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(20.dp)
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = item,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (checked) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    textDecoration = if (checked) TextDecoration.LineThrough else TextDecoration.None
                )
            }
        }
    }
}
