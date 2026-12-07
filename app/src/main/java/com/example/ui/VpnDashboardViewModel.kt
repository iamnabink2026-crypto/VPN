package com.example.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AegisDatabase
import com.example.data.AegisPreferences
import com.example.data.AegisSettings
import com.example.data.ConfImportResult
import com.example.data.ConfigParserValidator
import com.example.data.ConfigValidationResult
import com.example.data.UsCityHub
import com.example.data.UsServerDraft
import com.example.data.UsServerEntity
import com.example.data.UsServerProfile
import com.example.data.UsServerRepository
import com.example.vpn.LatencyProber
import com.example.vpn.VpnConnectionState
import com.example.vpn.VpnRuntimeSnapshot
import com.example.vpn.VpnRuntimeStore
import com.example.vpn.VpnStartResult
import com.example.vpn.VpnTunnelController
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AegisTab {
    SHIELD,
    US_NODES,
    SECURITY
}

sealed interface VpnUiEffect {
    data class RequestSystemConsent(val intent: Intent) : VpnUiEffect
    data class ShowMessage(val message: String) : VpnUiEffect
}

data class EditorSheetState(
    val isOpen: Boolean = false,
    val isEditingExisting: Boolean = false,
    val hasExistingSecret: Boolean = false,
    val draft: UsServerDraft = UsServerDraft(),
    val fieldErrors: Map<String, String> = emptyMap()
)

data class VpnUiState(
    val selectedTab: AegisTab = AegisTab.SHIELD,
    val runtime: VpnRuntimeSnapshot = VpnRuntimeSnapshot(),
    val settings: AegisSettings = AegisSettings(),
    val servers: List<UsServerProfile> = emptyList(),
    val hubLatencies: Map<UsCityHub, Int?> = emptyMap(),
    val selectedCityFilter: UsCityHub? = null,
    val isProbingLatency: Boolean = false,
    val editorSheet: EditorSheetState = EditorSheetState()
) {
    val effectiveTargetServer: UsServerProfile?
        get() {
            if (servers.isEmpty()) return null
            if (settings.autoSelectFastestUs) {
                val customWithLatency = servers
                    .filter { !it.isBuiltIn && it.lastLatencyMs != null }
                    .minByOrNull { it.lastLatencyMs ?: Int.MAX_VALUE }
                if (customWithLatency != null) return customWithLatency

                val firstCustom = servers.firstOrNull { !it.isBuiltIn }
                if (firstCustom != null) return firstCustom

                return servers.minByOrNull { it.lastLatencyMs ?: Int.MAX_VALUE }
            }
            return servers.firstOrNull { it.id == settings.selectedServerId }
                ?: servers.firstOrNull()
        }

    val activeCityForMap: UsCityHub
        get() = if (runtime.state == VpnConnectionState.CONNECTED || runtime.state == VpnConnectionState.CONNECTING) {
            runtime.activeCityHub
        } else {
            effectiveTargetServer?.cityHub ?: UsCityHub.ASHBURN
        }
}

private data class LocalUiOverrides(
    val selectedTab: AegisTab = AegisTab.SHIELD,
    val hubLatencies: Map<UsCityHub, Int?> = emptyMap(),
    val selectedCityFilter: UsCityHub? = null,
    val isProbingLatency: Boolean = false,
    val editorSheet: EditorSheetState = EditorSheetState()
)

class VpnDashboardViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = UsServerRepository(
        dao = AegisDatabase.getInstance(application).usServerDao(),
        preferences = AegisPreferences(application)
    )
    private val tunnelController = VpnTunnelController(application.applicationContext)

    private val localState = MutableStateFlow(LocalUiOverrides())
    private val _effects = Channel<VpnUiEffect>(Channel.BUFFERED)
    val effects: Flow<VpnUiEffect> = _effects.receiveAsFlow()

    private var pendingConsentEntity: UsServerEntity? = null
    private var pendingConsentSecret: String = ""

    val uiState: StateFlow<VpnUiState> = combine(
        repository.serversFlow,
        repository.settingsFlow,
        VpnRuntimeStore.snapshot,
        localState
    ) { servers, settings, runtime, local ->
        VpnUiState(
            selectedTab = local.selectedTab,
            runtime = runtime,
            settings = settings,
            servers = servers,
            hubLatencies = local.hubLatencies,
            selectedCityFilter = local.selectedCityFilter,
            isProbingLatency = local.isProbingLatency,
            editorSheet = local.editorSheet
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = VpnUiState()
    )

    init {
        viewModelScope.launch {
            repository.ensureDefaultShieldProfile()
            probeAllLatenciesInternal()
        }
    }

    fun selectTab(tab: AegisTab) {
        localState.update { it.copy(selectedTab = tab) }
    }

    fun onToggleConnection() {
        val currentState = uiState.value.runtime.state
        if (currentState == VpnConnectionState.CONNECTED ||
            currentState == VpnConnectionState.CONNECTING ||
            currentState == VpnConnectionState.RECONNECTING
        ) {
            tunnelController.disconnect()
            return
        }

        val target = uiState.value.effectiveTargetServer
        if (target == null) {
            viewModelScope.launch {
                _effects.send(VpnUiEffect.ShowMessage("Add a US server profile to connect."))
            }
            return
        }
        connectToServerId(target.id)
    }

    private fun connectToServerId(serverId: Long) {
        viewModelScope.launch {
            val entity = repository.getEntityById(serverId)
            if (entity == null) {
                _effects.send(VpnUiEffect.ShowMessage("Selected US profile was not found."))
                return@launch
            }
            val secret = repository.decryptSecretForTunnel(entity)
            val settings = uiState.value.settings
            when (val result = tunnelController.prepareAndConnect(entity, secret, settings)) {
                is VpnStartResult.Started -> {
                    pendingConsentEntity = null
                    pendingConsentSecret = ""
                }
                is VpnStartResult.NeedsSystemConsent -> {
                    pendingConsentEntity = entity
                    pendingConsentSecret = secret
                    _effects.send(VpnUiEffect.RequestSystemConsent(result.consentIntent))
                }
                is VpnStartResult.Failed -> {
                    pendingConsentEntity = null
                    pendingConsentSecret = ""
                    _effects.send(VpnUiEffect.ShowMessage(result.message))
                }
            }
        }
    }

    fun onVpnConsentResult(granted: Boolean) {
        val entity = pendingConsentEntity
        val secret = pendingConsentSecret
        pendingConsentEntity = null
        pendingConsentSecret = ""

        if (!granted || entity == null) {
            VpnRuntimeStore.resetToDisconnected("VPN permission not granted")
            viewModelScope.launch {
                _effects.send(VpnUiEffect.ShowMessage("Android VPN authorization is required to connect."))
            }
            return
        }

        val result = tunnelController.resumeAfterConsent(entity, secret, uiState.value.settings)
        if (result is VpnStartResult.Failed) {
            viewModelScope.launch {
                _effects.send(VpnUiEffect.ShowMessage(result.message))
            }
        }
    }

    fun onSelectFastestUs() {
        viewModelScope.launch {
            repository.setAutoSelectFastestUs(true)
            localState.update { it.copy(selectedCityFilter = null) }
            probeAllLatenciesInternal()
            val runtime = uiState.value.runtime
            val target = uiState.value.effectiveTargetServer
            if (runtime.state == VpnConnectionState.CONNECTED && target != null && target.id != runtime.activeServerId) {
                tunnelController.disconnect()
                connectToServerId(target.id)
            }
        }
    }

    fun onSelectServer(profile: UsServerProfile) {
        viewModelScope.launch {
            repository.setSelectedServerId(profile.id)
            val runtime = uiState.value.runtime
            if (runtime.state == VpnConnectionState.CONNECTED && runtime.activeServerId != profile.id) {
                tunnelController.disconnect()
                connectToServerId(profile.id)
            } else {
                _effects.send(VpnUiEffect.ShowMessage("Selected ${profile.name} (${profile.cityHub.code})"))
            }
        }
    }

    fun onCityHubClicked(hub: UsCityHub) {
        val serversInHub = uiState.value.servers.filter { it.cityHub == hub }
        if (serversInHub.isNotEmpty()) {
            localState.update {
                val toggled = if (it.selectedCityFilter == hub) null else hub
                it.copy(selectedCityFilter = toggled)
            }
            val fastestInHub = serversInHub.minByOrNull { it.lastLatencyMs ?: Int.MAX_VALUE }
            if (fastestInHub != null) {
                onSelectServer(fastestInHub)
            }
        } else {
            openAddServerSheet(prefillCity = hub)
        }
    }

    fun clearCityFilter() {
        localState.update { it.copy(selectedCityFilter = null) }
    }

    fun onProbeLatencies() {
        viewModelScope.launch {
            probeAllLatenciesInternal()
            _effects.send(VpnUiEffect.ShowMessage("Live US node latencies updated"))
        }
    }

    private suspend fun probeAllLatenciesInternal() {
        if (localState.value.isProbingLatency) return
        localState.update { it.copy(isProbingLatency = true) }
        try {
            val currentServers = repository.getAllEntitiesOnce()
            coroutineScope {
                val serverJobs = currentServers.map { entity ->
                    async {
                        val domain = UsServerProfile(
                            id = entity.id,
                            name = entity.name,
                            cityHub = UsCityHub.fromNameOrDefault(entity.cityHub),
                            protocol = com.example.data.VpnProtocol.fromNameOrDefault(entity.protocol),
                            host = entity.host,
                            port = entity.port,
                            authMode = com.example.data.Ikev2AuthMode.fromNameOrDefault(entity.authMode),
                            username = entity.username,
                            hasStoredSecret = false,
                            peerPublicKey = entity.peerPublicKey,
                            tunnelAddress = entity.tunnelAddress,
                            dnsPrimary = entity.dnsPrimary,
                            dnsSecondary = entity.dnsSecondary,
                            mtu = entity.mtu,
                            lastLatencyMs = entity.lastLatencyMs,
                            isBuiltIn = entity.isBuiltIn
                        )
                        val rtt = LatencyProber.probeServer(domain)
                        repository.updateLatency(entity.id, rtt)
                    }
                }

                val hubJobs = UsCityHub.entries.map { hub ->
                    async { hub to LatencyProber.probeUsHub(hub) }
                }

                serverJobs.awaitAll()
                val measuredHubs = hubJobs.awaitAll().toMap()
                localState.update { it.copy(hubLatencies = measuredHubs) }
            }
        } finally {
            localState.update { it.copy(isProbingLatency = false) }
        }
    }

    fun openAddServerSheet(prefillCity: UsCityHub? = null) {
        val city = prefillCity ?: UsCityHub.NEW_YORK
        localState.update {
            it.copy(
                editorSheet = EditorSheetState(
                    isOpen = true,
                    isEditingExisting = false,
                    hasExistingSecret = false,
                    draft = UsServerDraft(
                        name = "${city.cityName} US Server",
                        cityHub = city
                    ),
                    fieldErrors = emptyMap()
                )
            )
        }
    }

    fun openEditServerSheet(profile: UsServerProfile) {
        localState.update {
            it.copy(
                editorSheet = EditorSheetState(
                    isOpen = true,
                    isEditingExisting = true,
                    hasExistingSecret = profile.hasStoredSecret,
                    draft = UsServerDraft(
                        id = profile.id,
                        name = profile.name,
                        cityHub = profile.cityHub,
                        protocol = profile.protocol,
                        host = profile.host,
                        port = profile.port.toString(),
                        authMode = profile.authMode,
                        username = profile.username,
                        secret = "",
                        peerPublicKey = profile.peerPublicKey,
                        tunnelAddress = profile.tunnelAddress,
                        dnsPrimary = profile.dnsPrimary,
                        dnsSecondary = profile.dnsSecondary,
                        mtu = profile.mtu.toString()
                    ),
                    fieldErrors = emptyMap()
                )
            )
        }
    }

    fun dismissEditorSheet() {
        localState.update { it.copy(editorSheet = EditorSheetState()) }
    }

    fun updateDraft(transform: (UsServerDraft) -> UsServerDraft) {
        localState.update { state ->
            state.copy(
                editorSheet = state.editorSheet.copy(
                    draft = transform(state.editorSheet.draft),
                    fieldErrors = emptyMap()
                )
            )
        }
    }

    fun onImportConfFile(rawText: String, fileName: String) {
        when (val parsed = ConfigParserValidator.parseWireGuardConf(rawText, fileName)) {
            is ConfImportResult.Success -> {
                localState.update {
                    it.copy(
                        selectedTab = AegisTab.US_NODES,
                        editorSheet = EditorSheetState(
                            isOpen = true,
                            isEditingExisting = false,
                            hasExistingSecret = false,
                            draft = parsed.draft,
                            fieldErrors = emptyMap()
                        )
                    )
                }
                viewModelScope.launch {
                    _effects.send(VpnUiEffect.ShowMessage("Imported .conf — review and save to Keystore Vault"))
                }
            }

            is ConfImportResult.Failure -> {
                viewModelScope.launch {
                    _effects.send(VpnUiEffect.ShowMessage(parsed.reason))
                }
            }
        }
    }

    fun saveServerDraft() {
        val sheet = localState.value.editorSheet
        when (val result = ConfigParserValidator.validateDraft(sheet.draft, sheet.hasExistingSecret)) {
            is ConfigValidationResult.Invalid -> {
                localState.update {
                    it.copy(editorSheet = it.editorSheet.copy(fieldErrors = result.fieldErrors))
                }
            }

            is ConfigValidationResult.Valid -> {
                viewModelScope.launch {
                    val savedId = repository.saveProfile(
                        draft = result.normalized,
                        port = result.parsedPort,
                        mtu = result.parsedMtu
                    )
                    repository.setSelectedServerId(savedId)
                    localState.update { it.copy(editorSheet = EditorSheetState()) }
                    _effects.send(VpnUiEffect.ShowMessage("Saved ${result.normalized.name} (encrypted at rest)"))
                    probeAllLatenciesInternal()
                }
            }
        }
    }

    fun deleteCustomServer(profile: UsServerProfile) {
        if (profile.isBuiltIn) return
        viewModelScope.launch {
            if (uiState.value.runtime.activeServerId == profile.id &&
                uiState.value.runtime.state == VpnConnectionState.CONNECTED
            ) {
                tunnelController.disconnect()
            }
            repository.deleteCustomProfile(profile.id)
            _effects.send(VpnUiEffect.ShowMessage("Removed ${profile.name}"))
        }
    }

    fun toggleAutoReconnect(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoReconnectGuard(enabled)
        }
    }

    fun toggleBlockIpv6(enabled: Boolean) {
        viewModelScope.launch {
            repository.setBlockIpv6Leaks(enabled)
        }
    }

    fun selectPreferredUsDns(dns: String) {
        if (!ConfigParserValidator.isValidIpv4(dns)) return
        viewModelScope.launch {
            repository.setPreferredUsDns(dns)
            _effects.send(VpnUiEffect.ShowMessage("Preferred US DNS set to $dns"))
        }
    }

    fun openSystemVpnSettings(context: Context) {
        tunnelController.openSystemVpnSettings(context)
    }
}
