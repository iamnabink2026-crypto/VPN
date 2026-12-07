package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.UsCityHub
import com.example.data.UsServerProfile
import com.example.ui.VpnUiState
import com.example.ui.components.LatencyBadge
import com.example.ui.components.TacticalCard
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.OnEmerald
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.SignalCyanDim
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.TacticalBorder
import com.example.ui.theme.TacticalEmerald
import com.example.ui.theme.TacticalEmeraldDim
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun UsNodesScreen(
    uiState: VpnUiState,
    onSelectFastestUs: () -> Unit,
    onSelectServer: (UsServerProfile) -> Unit,
    onCityHubClick: (UsCityHub) -> Unit,
    onClearCityFilter: () -> Unit,
    onProbeLatency: () -> Unit,
    onOpenAddServer: () -> Unit,
    onOpenEditServer: (UsServerProfile) -> Unit,
    onDeleteServer: (UsServerProfile) -> Unit,
    onTriggerImportConf: () -> Unit,
    modifier: Modifier = Modifier
) {
    val customServers = uiState.servers.filter { !it.isBuiltIn }
    val filteredCustomServers = if (uiState.selectedCityFilter != null) {
        customServers.filter { it.cityHub == uiState.selectedCityFilter }
    } else {
        customServers
    }
    val builtInShields = uiState.servers.filter { it.isBuiltIn }
    val activeTargetId = uiState.effectiveTargetServer?.id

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
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header + Probe Action
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "US Server Nodes",
                            style = MaterialTheme.typography.headlineMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "US-only routing · Unlimited profiles & bandwidth",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }

                    IconButton(
                        onClick = onProbeLatency,
                        enabled = !uiState.isProbingLatency,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("probe_latency_button")
                    ) {
                        if (uiState.isProbingLatency) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.dp,
                                color = TacticalEmerald
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = stringResource(R.string.cd_probe_latency),
                                tint = SignalCyan
                            )
                        }
                    }
                }
            }

            // Quick Action Row: Add US Server & Import .conf
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onOpenAddServer,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("add_us_server_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TacticalEmerald,
                            contentColor = OnEmerald
                        )
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.add_us_server),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    OutlinedButton(
                        onClick = onTriggerImportConf,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("import_conf_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SignalCyan.copy(alpha = 0.6f))
                    ) {
                        Icon(
                            Icons.Filled.FileOpen,
                            contentDescription = null,
                            tint = SignalCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.import_conf),
                            style = MaterialTheme.typography.labelLarge,
                            color = SignalCyan
                        )
                    }
                }
            }

            // Fastest US Auto-Select Card
            item {
                val isAuto = uiState.settings.autoSelectFastestUs
                TacticalCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable(onClick = onSelectFastestUs)
                        .testTag("fastest_us_card"),
                    borderColor = if (isAuto) TacticalEmerald else TacticalBorder,
                    containerColor = if (isAuto) TacticalEmeraldDim.copy(alpha = 0.45f) else SlateSurface
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = TacticalEmeraldDim,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Bolt,
                                    contentDescription = null,
                                    tint = TacticalEmerald,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.fastest_us_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = stringResource(R.string.fastest_us_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        if (isAuto) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = TacticalEmerald,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }

            // US City Hubs Picker (2x3 tactical grid)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.us_hubs_section),
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                    if (uiState.selectedCityFilter != null) {
                        Text(
                            text = "Clear Filter",
                            style = MaterialTheme.typography.labelMedium,
                            color = SignalCyan,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(onClick = onClearCityFilter)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            item {
                val hubs = UsCityHub.entries
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    hubs.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { hub ->
                                val count = uiState.servers.count { it.cityHub == hub }
                                val isFiltered = uiState.selectedCityFilter == hub
                                UsCityHubTile(
                                    hub = hub,
                                    serverCount = count,
                                    latencyMs = uiState.hubLatencies[hub],
                                    isSelected = isFiltered,
                                    onClick = { onCityHubClick(hub) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // Configured Custom US Server Profiles Section
            item {
                Text(
                    text = stringResource(R.string.configured_servers_section),
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (filteredCustomServers.isEmpty()) {
                item {
                    TacticalCard(borderColor = TacticalBorder) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Filled.VpnKey,
                                contentDescription = null,
                                tint = SignalCyan,
                                modifier = Modifier.size(32.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (uiState.selectedCityFilter != null) {
                                    "No servers saved in ${uiState.selectedCityFilter.displayLocation}"
                                } else {
                                    "No custom US servers configured yet"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Add your US IKEv2/IPsec server credentials or import a WireGuard .conf file. All keys stay encrypted on-device.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            } else {
                items(filteredCustomServers, key = { it.id }) { profile ->
                    UsServerProfileCard(
                        profile = profile,
                        isActiveTarget = activeTargetId == profile.id && !uiState.settings.autoSelectFastestUs,
                        onSelect = { onSelectServer(profile) },
                        onEdit = { onOpenEditServer(profile) },
                        onDelete = { onDeleteServer(profile) }
                    )
                }
            }

            // Built-in Instant US DNS Shield Section
            if (builtInShields.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.built_in_shield_section),
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                items(builtInShields, key = { it.id }) { shield ->
                    UsServerProfileCard(
                        profile = shield,
                        isActiveTarget = activeTargetId == shield.id,
                        onSelect = { onSelectServer(shield) },
                        onEdit = null,
                        onDelete = null
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun UsCityHubTile(
    hub: UsCityHub,
    serverCount: Int,
    latencyMs: Int?,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("city_hub_${hub.name.lowercase()}"),
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) SignalCyanDim.copy(alpha = 0.65f) else SlateSurface,
        border = BorderStroke(1.dp, if (isSelected) SignalCyan else TacticalBorder)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = hub.code,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (isSelected) SignalCyan else TextSecondary
                )
                LatencyBadge(latencyMs = latencyMs)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = hub.cityName,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (serverCount > 0) {
                    "$serverCount node${if (serverCount > 1) "s" else ""} ready"
                } else {
                    "Tap to add server"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (serverCount > 0) TacticalEmerald else TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun UsServerProfileCard(
    profile: UsServerProfile,
    isActiveTarget: Boolean,
    onSelect: () -> Unit,
    onEdit: (() -> Unit)?,
    onDelete: (() -> Unit)?
) {
    TacticalCard(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onSelect)
            .testTag("server_card_${profile.id}"),
        borderColor = if (isActiveTarget) TacticalEmerald else TacticalBorder,
        containerColor = if (isActiveTarget) SlateElevated else SlateSurface
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (profile.isBuiltIn) SignalCyanDim else TacticalEmeraldDim,
                modifier = Modifier.size(42.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (profile.isBuiltIn) Icons.Filled.Dns else Icons.Filled.Key,
                        contentDescription = null,
                        tint = if (profile.isBuiltIn) SignalCyan else TacticalEmerald,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = profile.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = ObsidianBg,
                        border = BorderStroke(1.dp, TacticalBorder)
                    ) {
                        Text(
                            text = profile.cityHub.code,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = SignalCyan
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${profile.protocol.shortLabel} · ${profile.endpointDisplay}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))
            LatencyBadge(latencyMs = profile.lastLatencyMs)
        }

        if (onEdit != null || onDelete != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (profile.hasStoredSecret) "Keystore AES-256 Encrypted" else "No Secret Stored",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (profile.hasStoredSecret) TacticalEmerald else TextMuted
                )
                Row {
                    if (onEdit != null) {
                        IconButton(
                            onClick = onEdit,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = stringResource(R.string.cd_edit_server),
                                tint = TextSecondary
                            )
                        }
                    }
                    if (onDelete != null) {
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = stringResource(R.string.cd_delete_server),
                                tint = CrimsonAlert
                            )
                        }
                    }
                }
            }
        }
    }
}
