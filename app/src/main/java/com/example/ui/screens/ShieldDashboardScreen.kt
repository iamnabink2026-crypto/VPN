package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.VpnUiState
import com.example.ui.components.LatencyBadge
import com.example.ui.components.LiveSpeedGraphCard
import com.example.ui.components.ShieldPowerCore
import com.example.ui.components.TacticalCard
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.RadarAmber
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.SignalCyanDim
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.TacticalBorder
import com.example.ui.theme.TacticalEmerald
import com.example.ui.theme.TacticalEmeraldDim
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.vpn.TelemetryFormatter
import com.example.vpn.VpnConnectionState

@Composable
fun ShieldDashboardScreen(
    uiState: VpnUiState,
    onToggleConnection: () -> Unit,
    onOpenUsNodes: () -> Unit,
    onOpenSecurity: () -> Unit,
    modifier: Modifier = Modifier
) {
    val runtime = uiState.runtime
    val isConnected = runtime.state == VpnConnectionState.CONNECTED
    val targetServer = uiState.effectiveTargetServer
    val displayHub = uiState.activeCityForMap

    val statusText = when (runtime.state) {
        VpnConnectionState.DISCONNECTED -> stringResource(R.string.status_disconnected)
        VpnConnectionState.PREPARING -> stringResource(R.string.status_preparing)
        VpnConnectionState.CONNECTING -> stringResource(R.string.status_connecting)
        VpnConnectionState.CONNECTED -> stringResource(R.string.status_connected)
        VpnConnectionState.RECONNECTING -> stringResource(R.string.status_reconnecting)
        VpnConnectionState.ERROR -> stringResource(R.string.status_error)
    }

    val statusColor = when (runtime.state) {
        VpnConnectionState.CONNECTED -> TacticalEmerald
        VpnConnectionState.CONNECTING,
        VpnConnectionState.PREPARING,
        VpnConnectionState.RECONNECTING -> RadarAmber
        VpnConnectionState.ERROR -> CrimsonAlert
        VpnConnectionState.DISCONNECTED -> TextSecondary
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top Tactical Brand Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.GppGood,
                                contentDescription = null,
                                tint = TacticalEmerald,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "AEGIS US",
                                style = MaterialTheme.typography.headlineSmall,
                                color = TextPrimary
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = SignalCyanDim.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, SignalCyan.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = stringResource(R.string.unlimited_badge),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = SignalCyan
                            )
                        }
                    }

                    IconButton(
                        onClick = onOpenSecurity,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("header_security_shortcut")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Security,
                            contentDescription = stringResource(R.string.nav_security),
                            tint = if (uiState.settings.autoReconnectGuard) TacticalEmerald else TextSecondary
                        )
                    }
                }
            }

            // Hero Tactical US Radar Backdrop + Central One-Tap Power Core
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(SlateElevated.copy(alpha = 0.45f))
                        .padding(bottom = 18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    // Generated Continental US Tactical Radar Grid Backdrop
                    Image(
                        painter = painterResource(id = R.drawable.img_us_grid_1796655234202),
                        contentDescription = stringResource(R.string.cd_us_radar_map),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .matchParentSize()
                            .alpha(if (isConnected) 0.48f else 0.28f)
                    )

                    // Vignette gradient to keep status text and power core ultra-crisp
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        ObsidianBg.copy(alpha = 0.72f),
                                        ObsidianBg.copy(alpha = 0.30f),
                                        ObsidianBg.copy(alpha = 0.88f)
                                    )
                                )
                            )
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Status pill
                        Surface(
                            shape = CircleShape,
                            color = statusColor.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(statusColor)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = statusColor
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        ShieldPowerCore(
                            state = runtime.state,
                            onToggle = onToggleConnection
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = if (isConnected) {
                                stringResource(R.string.tap_to_disconnect)
                            } else {
                                stringResource(R.string.tap_to_connect)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )

                        val cipherText = if (isConnected) {
                            runtime.activeProtocol.cipherLabel
                        } else {
                            targetServer?.protocol?.cipherLabel ?: "AES-256-GCM · US TUN"
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = ObsidianBg.copy(alpha = 0.78f),
                            border = BorderStroke(1.dp, TacticalBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = if (isConnected) TacticalEmerald else SignalCyan,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = cipherText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Active US Node Quick Selector Card
            item {
                TacticalCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable(onClick = onOpenUsNodes)
                        .testTag("active_us_node_card"),
                    borderColor = if (isConnected) TacticalEmerald.copy(alpha = 0.55f) else TacticalBorder
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (uiState.settings.autoSelectFastestUs) {
                                TacticalEmeraldDim
                            } else {
                                SignalCyanDim
                            },
                            modifier = Modifier.size(46.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (uiState.settings.autoSelectFastestUs) {
                                        Icons.Filled.Bolt
                                    } else {
                                        Icons.Filled.Public
                                    },
                                    contentDescription = null,
                                    tint = if (uiState.settings.autoSelectFastestUs) {
                                        TacticalEmerald
                                    } else {
                                        SignalCyan
                                    },
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (uiState.settings.autoSelectFastestUs) {
                                    "FASTEST US · ${displayHub.code}"
                                } else {
                                    "PINNED US NODE · ${displayHub.code}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (uiState.settings.autoSelectFastestUs) TacticalEmerald else SignalCyan
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = targetServer?.name ?: displayHub.displayLocation,
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${displayHub.displayLocation} · ${targetServer?.endpointDisplay ?: "US Gateway"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        LatencyBadge(
                            latencyMs = targetServer?.lastLatencyMs ?: uiState.hubLatencies[displayHub]
                        )

                        Spacer(modifier = Modifier.width(4.dp))

                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = TextSecondary
                        )
                    }
                }
            }

            // Live Speed Graph Card
            item {
                LiveSpeedGraphCard(
                    isConnected = isConnected,
                    downloadRate = runtime.downloadBytesPerSec,
                    uploadRate = runtime.uploadBytesPerSec,
                    peakRate = runtime.peakRateBytesPerSec,
                    history = runtime.speedHistory
                )
            }

            // Session & Cumulative Telemetry Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TelemetryStatTile(
                        label = stringResource(R.string.telemetry_session_time),
                        value = TelemetryFormatter.formatDuration(runtime.elapsedSeconds),
                        accent = if (isConnected) TacticalEmerald else TextSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    TelemetryStatTile(
                        label = stringResource(R.string.telemetry_session_data),
                        value = TelemetryFormatter.formatBytes(
                            runtime.sessionDownloadBytes + runtime.sessionUploadBytes
                        ),
                        accent = SignalCyan,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Status / Diagnostics Banner if Error or Detail Present
            if (runtime.statusDetail.isNotBlank() &&
                (runtime.state == VpnConnectionState.ERROR || runtime.state == VpnConnectionState.RECONNECTING)
            ) {
                item {
                    TacticalCard(
                        borderColor = if (runtime.state == VpnConnectionState.ERROR) CrimsonAlert else RadarAmber
                    ) {
                        Text(
                            text = runtime.statusDetail,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (runtime.state == VpnConnectionState.ERROR) CrimsonAlert else RadarAmber
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun TelemetryStatTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    TacticalCard(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold
            ),
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
