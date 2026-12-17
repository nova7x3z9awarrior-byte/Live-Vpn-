package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.Cobalt600
import com.example.ui.theme.LocalPulseGateColors
import com.example.ui.theme.PureWhite
import java.util.Locale

@Composable
fun PulseGateLogoMark(
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    containerColor: Color = Cobalt600,
    shieldColor: Color = PureWhite,
    accentColor: Color = Color(0xFF38BDF8),
    contentDescriptionText: String = "PulseGate logo"
) {
    Surface(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = contentDescriptionText },
        color = containerColor,
        shape = RoundedCornerShape(size * 0.28f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(size * 0.2f)
                .drawWithCache {
                    val w = this.size.width
                    val h = this.size.height

                    val shieldPath = Path().apply {
                        moveTo(w * 0.5f, h * 0.04f)
                        lineTo(w * 0.92f, h * 0.22f)
                        lineTo(w * 0.92f, h * 0.52f)
                        cubicTo(w * 0.92f, h * 0.76f, w * 0.72f, h * 0.91f, w * 0.5f, h * 0.97f)
                        cubicTo(w * 0.28f, h * 0.91f, w * 0.08f, h * 0.76f, w * 0.08f, h * 0.52f)
                        lineTo(w * 0.08f, h * 0.22f)
                        close()
                    }
                    val boltPath = Path().apply {
                        moveTo(w * 0.56f, h * 0.23f)
                        lineTo(w * 0.34f, h * 0.54f)
                        lineTo(w * 0.52f, h * 0.54f)
                        lineTo(w * 0.44f, h * 0.79f)
                        lineTo(w * 0.67f, h * 0.46f)
                        lineTo(w * 0.49f, h * 0.46f)
                        close()
                    }
                    val strokeStyle = Stroke(width = w * 0.11f, join = StrokeJoin.Round)
                    val nodeRadius = w * 0.06f
                    val leftDot = Offset(w * 0.26f, h * 0.36f)
                    val rightDot = Offset(w * 0.74f, h * 0.62f)
                    val lineEnd = Offset(w * 0.40f, h * 0.45f)
                    val lineWidth = w * 0.055f

                    onDrawBehind {
                        drawPath(
                            path = shieldPath,
                            color = shieldColor,
                            style = strokeStyle
                        )
                        drawPath(path = boltPath, color = accentColor)
                        drawCircle(color = shieldColor, radius = nodeRadius, center = leftDot)
                        drawCircle(color = accentColor, radius = nodeRadius, center = rightDot)
                        drawLine(
                            color = shieldColor,
                            start = leftDot,
                            end = lineEnd,
                            strokeWidth = lineWidth,
                            cap = StrokeCap.Round
                        )
                    }
                }
        ) {}
    }
}

@Composable
fun SolidTag(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = containerColor,
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = text,
            color = contentColor,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
fun MetricCard(
    label: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    leadingIcon: @Composable (() -> Unit)? = null
) {
    val semantic = LocalPulseGateColors.current
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, semantic.cardBorder)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (leadingIcon != null) {
                    leadingIcon()
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

fun formatDuration(elapsedMs: Long): String {
    val totalSeconds = (elapsedMs / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
}

fun formatThroughput(bytesPerSec: Long): String {
    if (bytesPerSec <= 0L) return "0 KB/s"
    val kbps = bytesPerSec / 1024.0
    return if (kbps >= 1024.0) {
        String.format(Locale.US, "%.2f MB/s", kbps / 1024.0)
    } else {
        String.format(Locale.US, "%.0f KB/s", kbps)
    }
}

fun formatTotalData(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) {
        String.format(Locale.US, "%.2f GB", mb / 1024.0)
    } else {
        String.format(Locale.US, "%.1f MB", mb)
    }
}

fun formatMbps(mbps: Double): String {
    return if (mbps >= 100.0) {
        String.format(Locale.US, "%.0f Mbps", mbps)
    } else if (mbps >= 1.0) {
        String.format(Locale.US, "%.1f Mbps", mbps)
    } else {
        "<1 Mbps"
    }
}
