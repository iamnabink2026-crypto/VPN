package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.CrimsonDim
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.RadarAmber
import com.example.ui.theme.RadarAmberDim
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.TacticalBorder
import com.example.ui.theme.TacticalBorderStrong
import com.example.ui.theme.TacticalEmerald
import com.example.ui.theme.TacticalEmeraldDim
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.vpn.SpeedSample
import com.example.vpn.TelemetryFormatter
import com.example.vpn.VpnConnectionState

@Composable
fun TacticalCard(
    modifier: Modifier = Modifier,
    borderColor: Color = TacticalBorder,
    containerColor: Color = SlateSurface.copy(alpha = 0.92f),
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            content = content
        )
    }
}

@Composable
fun ShieldPowerCore(
    state: VpnConnectionState,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "shield_press_scale"
    )

    val accentColor by animateColorAsState(
        targetValue = when (state) {
            VpnConnectionState.CONNECTED -> TacticalEmerald
            VpnConnectionState.CONNECTING,
            VpnConnectionState.PREPARING,
            VpnConnectionState.RECONNECTING -> RadarAmber
            VpnConnectionState.ERROR -> CrimsonAlert
            VpnConnectionState.DISCONNECTED -> SignalCyan
        },
        animationSpec = tween(260),
        label = "shield_accent_color"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "shield_radar")
    val radarSweep by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (state == VpnConnectionState.CONNECTED) 9000 else 2200,
                easing = LinearEasing
            )
        ),
        label = "radar_sweep"
    )
    val pulseFactor by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "shield_pulse"
    )

    val cdLabel = stringResource(R.string.cd_power_shield)

    Box(
        modifier = modifier
            .size(216.dp)
            .scale(pressScale)
            .semantics { contentDescription = cdLabel }
            .testTag("power_shield_button"),
        contentAlignment = Alignment.Center
    ) {
        // Animated tactical radar & aura rings
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val outerRadius = size.minDimension / 2f - 4.dp.toPx()

            // Ambient radial glow
            val glowAlpha = if (state == VpnConnectionState.CONNECTED) 0.24f else 0.11f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accentColor.copy(alpha = glowAlpha),
                        Color.Transparent
                    ),
                    center = center,
                    radius = outerRadius * (if (state == VpnConnectionState.CONNECTED) pulseFactor else 1f)
                ),
                radius = outerRadius,
                center = center
            )

            // Outer hairline tactical ring
            drawCircle(
                color = if (state == VpnConnectionState.CONNECTED) {
                    accentColor.copy(alpha = 0.45f)
                } else {
                    TacticalBorderStrong
                },
                radius = outerRadius - 6.dp.toPx(),
                center = center,
                style = Stroke(width = 1.5.dp.toPx())
            )

            // Sweeping orbital arc during active states
            if (state != VpnConnectionState.DISCONNECTED) {
                val arcRadius = outerRadius - 6.dp.toPx()
                rotate(degrees = radarSweep, pivot = center) {
                    drawArc(
                        brush = Brush.sweepGradient(
                            0.0f to Color.Transparent,
                            0.65f to accentColor.copy(alpha = 0.25f),
                            1.0f to accentColor
                        ),
                        startAngle = 0f,
                        sweepAngle = if (state == VpnConnectionState.CONNECTED) 130f else 220f,
                        useCenter = false,
                        topLeft = Offset(center.x - arcRadius, center.y - arcRadius),
                        size = Size(arcRadius * 2, arcRadius * 2),
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }

            // Inner segmented reticle ticks
            val tickOuter = outerRadius - 14.dp.toPx()
            val tickInner = outerRadius - 20.dp.toPx()
            for (angleDeg in 0 until 360 step 30) {
                val rad = Math.toRadians(angleDeg.toDouble())
                val start = Offset(
                    center.x + (tickInner * kotlin.math.cos(rad)).toFloat(),
                    center.y + (tickInner * kotlin.math.sin(rad)).toFloat()
                )
                val end = Offset(
                    center.x + (tickOuter * kotlin.math.cos(rad)).toFloat(),
                    center.y + (tickOuter * kotlin.math.sin(rad)).toFloat()
                )
                drawLine(
                    color = accentColor.copy(alpha = if (angleDeg % 90 == 0) 0.55f else 0.18f),
                    start = start,
                    end = end,
                    strokeWidth = if (angleDeg % 90 == 0) 2.dp.toPx() else 1.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }

        // Tactile center core button
        Surface(
            modifier = Modifier
                .size(144.dp)
                .clip(CircleShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(bounded = true, color = accentColor),
                    role = Role.Button,
                    onClick = onToggle
                ),
            shape = CircleShape,
            color = if (state == VpnConnectionState.CONNECTED) {
                TacticalEmeraldDim.copy(alpha = 0.85f)
            } else {
                SlateElevated
            },
            border = BorderStroke(
                width = 2.dp,
                color = if (state == VpnConnectionState.DISCONNECTED) TacticalBorderStrong else accentColor
            ),
            shadowElevation = 10.dp
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = when (state) {
                        VpnConnectionState.CONNECTED -> Icons.Filled.Shield
                        VpnConnectionState.CONNECTING,
                        VpnConnectionState.PREPARING,
                        VpnConnectionState.RECONNECTING -> Icons.Filled.Sync
                        VpnConnectionState.ERROR -> Icons.Filled.Warning
                        VpnConnectionState.DISCONNECTED -> Icons.Filled.PowerSettingsNew
                    },
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(44.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = when (state) {
                        VpnConnectionState.CONNECTED -> "ON"
                        VpnConnectionState.CONNECTING,
                        VpnConnectionState.PREPARING -> "SYNC"
                        VpnConnectionState.RECONNECTING -> "GUARD"
                        VpnConnectionState.ERROR -> "RETRY"
                        VpnConnectionState.DISCONNECTED -> "CONNECT"
                    },
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.6.sp
                    ),
                    color = TextPrimary
                )
            }
        }
    }
}

@Composable
fun LiveSpeedGraphCard(
    isConnected: Boolean,
    downloadRate: Long,
    uploadRate: Long,
    peakRate: Long,
    history: List<SpeedSample>,
    modifier: Modifier = Modifier
) {
    TacticalCard(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.telemetry_live_speed),
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary
            )
            Text(
                text = if (isConnected) "PEAK ${TelemetryFormatter.formatRate(peakRate)}" else "IDLE",
                style = MaterialTheme.typography.labelSmall,
                color = if (isConnected) TacticalEmerald else TextMuted
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            SpeedLegendItem(
                label = stringResource(R.string.telemetry_download),
                value = TelemetryFormatter.formatRate(downloadRate),
                dotColor = TacticalEmerald,
                modifier = Modifier.weight(1f)
            )
            SpeedLegendItem(
                label = stringResource(R.string.telemetry_upload),
                value = TelemetryFormatter.formatRate(uploadRate),
                dotColor = SignalCyan,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(104.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(ObsidianBg.copy(alpha = 0.72f))
                .padding(horizontal = 8.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            if (!isConnected || history.size < 2) {
                Text(
                    text = stringResource(R.string.telemetry_waiting_traffic),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
            } else {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val maxVal = peakRate.coerceAtLeast(1024L).toFloat()

                    // Horizontal tactical reference gridlines
                    listOf(0.25f, 0.5f, 0.75f).forEach { fraction ->
                        val y = h * fraction
                        drawLine(
                            color = TacticalBorder.copy(alpha = 0.55f),
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    val stepX = w / (history.size - 1).coerceAtLeast(1)

                    fun drawCurve(
                        extractor: (SpeedSample) -> Long,
                        strokeColor: Color
                    ) {
                        val linePath = Path()
                        val fillPath = Path()

                        history.forEachIndexed { idx, sample ->
                            val x = idx * stepX
                            val normalized = (extractor(sample).toFloat() / maxVal).coerceIn(0f, 1f)
                            val y = h - (normalized * (h - 6.dp.toPx())) - 3.dp.toPx()
                            if (idx == 0) {
                                linePath.moveTo(x, y)
                                fillPath.moveTo(x, h)
                                fillPath.lineTo(x, y)
                            } else {
                                linePath.lineTo(x, y)
                                fillPath.lineTo(x, y)
                            }
                        }
                        fillPath.lineTo(w, h)
                        fillPath.close()

                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    strokeColor.copy(alpha = 0.28f),
                                    Color.Transparent
                                )
                            )
                        )
                        drawPath(
                            path = linePath,
                            color = strokeColor,
                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }

                    drawCurve({ it.uploadBytesPerSec }, SignalCyan)
                    drawCurve({ it.downloadBytesPerSec }, TacticalEmerald)
                }
            }
        }
    }
}

@Composable
private fun SpeedLegendItem(
    label: String,
    value: String,
    dotColor: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold
            ),
            color = TextPrimary
        )
    }
}

@Composable
fun LatencyBadge(
    latencyMs: Int?,
    modifier: Modifier = Modifier
) {
    val (bg, fg, label) = when {
        latencyMs == null -> Triple(SlateElevated, TextMuted, "— ms")
        latencyMs < 55 -> Triple(TacticalEmeraldDim, TacticalEmerald, "${latencyMs} ms")
        latencyMs < 120 -> Triple(RadarAmberDim, RadarAmber, "${latencyMs} ms")
        else -> Triple(CrimsonDim, CrimsonAlert, "${latencyMs} ms")
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.35f))
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelMedium,
            color = fg
        )
    }
}
