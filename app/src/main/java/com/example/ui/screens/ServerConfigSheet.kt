package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.Ikev2AuthMode
import com.example.data.UsCityHub
import com.example.data.UsServerDraft
import com.example.data.VpnProtocol
import com.example.ui.EditorSheetState
import com.example.ui.theme.OnEmerald
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.SignalCyanDim
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.TacticalEmerald
import com.example.ui.theme.TacticalEmeraldDim
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ServerConfigSheet(
    sheetState: EditorSheetState,
    onDismiss: () -> Unit,
    onUpdateDraft: ((UsServerDraft) -> UsServerDraft) -> Unit,
    onImportConfClick: () -> Unit,
    onSave: () -> Unit
) {
    if (!sheetState.isOpen) return

    val modalState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showSecret by remember { mutableStateOf(false) }
    val draft = sheetState.draft
    val errors = sheetState.fieldErrors

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = modalState,
        containerColor = SlateSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (sheetState.isEditingExisting) "Edit US Server" else "Add US Server",
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary
                )
                OutlinedButton(
                    onClick = onImportConfClick,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, SignalCyan.copy(alpha = 0.6f))
                ) {
                    Icon(Icons.Filled.FileOpen, contentDescription = null, tint = SignalCyan)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Import .conf", color = SignalCyan)
                }
            }

            // Protocol Selector
            Text(
                text = "VPN PROTOCOL",
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(VpnProtocol.IKEV2_IPSEC, VpnProtocol.CUSTOM_TUN).forEach { proto ->
                    val selected = draft.protocol == proto
                    FilterChip(
                        selected = selected,
                        onClick = {
                            val defaultPort = if (proto == VpnProtocol.IKEV2_IPSEC) "500" else "51820"
                            onUpdateDraft { it.copy(protocol = proto, port = defaultPort) }
                        },
                        label = { Text(proto.shortLabel) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = TacticalEmeraldDim,
                            selectedLabelColor = TacticalEmerald
                        )
                    )
                }
            }

            // US City Hub Selector
            Text(
                text = "US CITY HUB",
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                UsCityHub.entries.forEach { hub ->
                    FilterChip(
                        selected = draft.cityHub == hub,
                        onClick = { onUpdateDraft { it.copy(cityHub = hub) } },
                        label = { Text("${hub.code} · ${hub.cityName}") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SignalCyanDim,
                            selectedLabelColor = SignalCyan
                        )
                    )
                }
            }

            OutlinedTextField(
                value = draft.name,
                onValueChange = { v -> onUpdateDraft { it.copy(name = v) } },
                label = { Text("Server Label") },
                isError = errors.containsKey("name"),
                supportingText = errors["name"]?.let { msg -> { Text(msg) } },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("server_name_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = draft.host,
                    onValueChange = { v -> onUpdateDraft { it.copy(host = v) } },
                    label = { Text("US Host / IP") },
                    placeholder = { Text("nyc.example.com") },
                    isError = errors.containsKey("host"),
                    supportingText = errors["host"]?.let { msg -> { Text(msg) } },
                    singleLine = true,
                    modifier = Modifier
                        .weight(2f)
                        .testTag("server_host_input")
                )
                OutlinedTextField(
                    value = draft.port,
                    onValueChange = { v -> onUpdateDraft { it.copy(port = v.filter { ch -> ch.isDigit() }) } },
                    label = { Text("Port") },
                    isError = errors.containsKey("port"),
                    supportingText = errors["port"]?.let { msg -> { Text(msg) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("server_port_input")
                )
            }

            if (draft.protocol == VpnProtocol.IKEV2_IPSEC) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Ikev2AuthMode.entries.forEach { mode ->
                        FilterChip(
                            selected = draft.authMode == mode,
                            onClick = { onUpdateDraft { it.copy(authMode = mode) } },
                            label = { Text(mode.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = draft.username,
                    onValueChange = { v -> onUpdateDraft { it.copy(username = v) } },
                    label = {
                        Text(
                            if (draft.authMode == Ikev2AuthMode.PRE_SHARED_KEY) "Local Identity" else "Username"
                        )
                    },
                    isError = errors.containsKey("username"),
                    supportingText = errors["username"]?.let { msg -> { Text(msg) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                OutlinedTextField(
                    value = draft.tunnelAddress,
                    onValueChange = { v -> onUpdateDraft { it.copy(tunnelAddress = v) } },
                    label = { Text("Tunnel Interface CIDR") },
                    placeholder = { Text("10.8.0.2/32") },
                    isError = errors.containsKey("tunnelAddress"),
                    supportingText = errors["tunnelAddress"]?.let { msg -> { Text(msg) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = draft.peerPublicKey,
                    onValueChange = { v -> onUpdateDraft { it.copy(peerPublicKey = v) } },
                    label = { Text("US Server Peer Public Key") },
                    isError = errors.containsKey("peerPublicKey"),
                    supportingText = errors["peerPublicKey"]?.let { msg -> { Text(msg) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            OutlinedTextField(
                value = draft.secret,
                onValueChange = { v -> onUpdateDraft { it.copy(secret = v) } },
                label = {
                    Text(
                        when {
                            draft.protocol == VpnProtocol.CUSTOM_TUN -> "Client Private Key (Keystore Vault)"
                            draft.authMode == Ikev2AuthMode.PRE_SHARED_KEY -> "Pre-Shared Key (Keystore Vault)"
                            else -> "Password (Keystore Vault)"
                        }
                    )
                },
                placeholder = {
                    if (sheetState.hasExistingSecret) Text("Leave blank to keep encrypted key")
                },
                isError = errors.containsKey("secret"),
                supportingText = errors["secret"]?.let { msg -> { Text(msg) } },
                singleLine = true,
                visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showSecret = !showSecret }) {
                        Icon(
                            imageVector = if (showSecret) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = "Toggle secret visibility"
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("server_secret_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = draft.dnsPrimary,
                    onValueChange = { v -> onUpdateDraft { it.copy(dnsPrimary = v) } },
                    label = { Text("US Primary DNS") },
                    isError = errors.containsKey("dnsPrimary"),
                    supportingText = errors["dnsPrimary"]?.let { msg -> { Text(msg) } },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = draft.mtu,
                    onValueChange = { v -> onUpdateDraft { it.copy(mtu = v.filter { ch -> ch.isDigit() }) } },
                    label = { Text("MTU") },
                    isError = errors.containsKey("mtu"),
                    supportingText = errors["mtu"]?.let { msg -> { Text(msg) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(0.7f)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Button(
                onClick = onSave,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_server_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = TacticalEmerald,
                    contentColor = OnEmerald
                )
            ) {
                Text(
                    text = "Save to Encrypted Vault",
                    style = MaterialTheme.typography.labelLarge
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
