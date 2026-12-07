package com.example.vpn

import android.content.Context
import android.content.Intent
import android.net.Ikev2VpnProfile
import android.net.TrafficStats
import android.net.VpnManager
import android.net.VpnService
import android.os.Build
import android.provider.Settings
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.example.data.AegisPreferences
import com.example.data.AegisSettings
import com.example.data.Ikev2AuthMode
import com.example.data.UsCityHub
import com.example.data.UsServerEntity
import com.example.data.VpnProtocol
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

sealed interface VpnStartResult {
    data object Started : VpnStartResult
    data class NeedsSystemConsent(val consentIntent: Intent) : VpnStartResult
    data class Failed(val message: String) : VpnStartResult
}

/**
 * Coordinates both real Android VPN engines:
 * 1) Platform IPsec/IKEv2 via Android VpnManager (API 30+, AES-256-GCM)
 * 2) Custom VpnService TUN via UsShieldVpnService (Custom US TUN & US DNS Shield)
 */
class VpnTunnelController(private val appContext: Context) {

    private val controllerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var ikev2TelemetryJob: Job? = null
    private var activeEngine: ActiveEngine = ActiveEngine.NONE

    private enum class ActiveEngine { NONE, VPN_SERVICE, IKEV2_PLATFORM }

    fun prepareAndConnect(
        entity: UsServerEntity,
        decryptedSecret: String,
        settings: AegisSettings
    ): VpnStartResult {
        val protocol = VpnProtocol.fromNameOrDefault(entity.protocol)
        return when (protocol) {
            VpnProtocol.IKEV2_IPSEC -> startPlatformIkev2(entity, decryptedSecret)
            VpnProtocol.CUSTOM_TUN,
            VpnProtocol.US_DNS_SHIELD -> startCustomVpnService(entity, settings)
        }
    }

    fun resumeAfterConsent(
        entity: UsServerEntity,
        decryptedSecret: String,
        settings: AegisSettings
    ): VpnStartResult {
        val protocol = VpnProtocol.fromNameOrDefault(entity.protocol)
        return when (protocol) {
            VpnProtocol.IKEV2_IPSEC -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    launchProvisionedIkev2(entity)
                } else {
                    VpnStartResult.Failed("Native IPsec/IKEv2 requires Android 11 or newer.")
                }
            }
            VpnProtocol.CUSTOM_TUN,
            VpnProtocol.US_DNS_SHIELD -> launchVpnServiceIntent(entity, settings)
        }
    }

    fun disconnect() {
        ikev2TelemetryJob?.cancel()
        ikev2TelemetryJob = null

        when (activeEngine) {
            ActiveEngine.IKEV2_PLATFORM -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    runCatching {
                        val vpnManager = appContext.getSystemService(VpnManager::class.java)
                        vpnManager?.stopProvisionedVpnProfile()
                    }
                }
                VpnRuntimeStore.resetToDisconnected("IKEv2 tunnel disconnected")
            }

            ActiveEngine.VPN_SERVICE, ActiveEngine.NONE -> {
                val intent = Intent(appContext, UsShieldVpnService::class.java).apply {
                    action = UsShieldVpnService.ACTION_DISCONNECT
                }
                runCatching { appContext.startService(intent) }
                VpnRuntimeStore.resetToDisconnected("Disconnected")
            }
        }
        activeEngine = ActiveEngine.NONE
    }

    private fun startCustomVpnService(
        entity: UsServerEntity,
        settings: AegisSettings
    ): VpnStartResult {
        val prepareIntent = VpnService.prepare(appContext)
        if (prepareIntent != null) {
            VpnRuntimeStore.update {
                it.copy(
                    state = VpnConnectionState.PREPARING,
                    statusDetail = "Awaiting Android VPN authorization…"
                )
            }
            return VpnStartResult.NeedsSystemConsent(prepareIntent)
        }
        return launchVpnServiceIntent(entity, settings)
    }

    private fun launchVpnServiceIntent(
        entity: UsServerEntity,
        settings: AegisSettings
    ): VpnStartResult {
        activeEngine = ActiveEngine.VPN_SERVICE
        val intent = Intent(appContext, UsShieldVpnService::class.java).apply {
            action = UsShieldVpnService.ACTION_CONNECT
            putExtra(UsShieldVpnService.EXTRA_APP_INITIATED, true)
            putExtra(UsShieldVpnService.EXTRA_SERVER_ID, entity.id)
            putExtra(UsShieldVpnService.EXTRA_SERVER_NAME, entity.name)
            putExtra(UsShieldVpnService.EXTRA_CITY_HUB, entity.cityHub)
            putExtra(UsShieldVpnService.EXTRA_PROTOCOL, entity.protocol)
            putExtra(UsShieldVpnService.EXTRA_HOST, entity.host)
            putExtra(UsShieldVpnService.EXTRA_PORT, entity.port)
            putExtra(UsShieldVpnService.EXTRA_TUNNEL_ADDRESS, entity.tunnelAddress)
            putExtra(UsShieldVpnService.EXTRA_DNS_PRIMARY, entity.dnsPrimary.ifBlank { settings.preferredUsDns })
            putExtra(UsShieldVpnService.EXTRA_DNS_SECONDARY, entity.dnsSecondary)
            putExtra(UsShieldVpnService.EXTRA_MTU, entity.mtu)
            putExtra(UsShieldVpnService.EXTRA_BLOCK_IPV6, settings.blockIpv6Leaks)
            putExtra(UsShieldVpnService.EXTRA_AUTO_RECONNECT, settings.autoReconnectGuard)
        }
        return runCatching {
            ContextCompat.startForegroundService(appContext, intent)
            VpnStartResult.Started
        }.getOrElse { err ->
            VpnRuntimeStore.update {
                it.copy(
                    state = VpnConnectionState.ERROR,
                    statusDetail = err.message ?: "Unable to start VPN service."
                )
            }
            VpnStartResult.Failed(err.message ?: "Unable to start VPN service.")
        }
    }

    private fun startPlatformIkev2(
        entity: UsServerEntity,
        decryptedSecret: String
    ): VpnStartResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return VpnStartResult.Failed(
                "Native Android IPsec/IKEv2 requires Android 11 (API 30) or higher."
            )
        }
        return provisionIkev2Profile(entity, decryptedSecret)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun provisionIkev2Profile(
        entity: UsServerEntity,
        decryptedSecret: String
    ): VpnStartResult {
        val vpnManager = appContext.getSystemService(VpnManager::class.java)
            ?: return VpnStartResult.Failed("Android VpnManager is unavailable on this device.")

        if (decryptedSecret.isBlank()) {
            return VpnStartResult.Failed("Missing IKEv2 secret. Edit this US profile to add credentials.")
        }

        return runCatching {
            val builder = Ikev2VpnProfile.Builder(entity.host, entity.username.ifBlank { "aegis-us" })
                .setMaxMtu(entity.mtu.coerceIn(1280, 1500))
                .setBypassable(false)

            when (Ikev2AuthMode.fromNameOrDefault(entity.authMode)) {
                Ikev2AuthMode.PRE_SHARED_KEY -> {
                    builder.setAuthPsk(decryptedSecret.toByteArray(Charsets.UTF_8))
                }
                Ikev2AuthMode.USERNAME_PASSWORD -> {
                    builder.setAuthUsernamePassword(
                        entity.username,
                        decryptedSecret,
                        null
                    )
                }
            }

            val profile = builder.build()
            val consentIntent = vpnManager.provisionVpnProfile(profile)
            if (consentIntent != null) {
                VpnRuntimeStore.update {
                    it.copy(
                        state = VpnConnectionState.PREPARING,
                        statusDetail = "Approve Android IPsec/IKEv2 profile…"
                    )
                }
                VpnStartResult.NeedsSystemConsent(consentIntent)
            } else {
                launchProvisionedIkev2(entity)
            }
        }.getOrElse { err ->
            VpnRuntimeStore.update {
                it.copy(
                    state = VpnConnectionState.ERROR,
                    statusDetail = err.message ?: "Failed to provision IPsec/IKEv2 profile."
                )
            }
            VpnStartResult.Failed(err.message ?: "Failed to provision IPsec/IKEv2 profile.")
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun launchProvisionedIkev2(entity: UsServerEntity): VpnStartResult {
        val vpnManager = appContext.getSystemService(VpnManager::class.java)
            ?: return VpnStartResult.Failed("Android VpnManager is unavailable.")

        return runCatching {
            vpnManager.startProvisionedVpnProfile()
            activeEngine = ActiveEngine.IKEV2_PLATFORM
            val startedAt = System.currentTimeMillis()
            val hub = UsCityHub.fromNameOrDefault(entity.cityHub)
            VpnRuntimeStore.update {
                it.copy(
                    state = VpnConnectionState.CONNECTED,
                    activeServerId = entity.id,
                    activeServerName = entity.name,
                    activeCityHub = hub,
                    activeProtocol = VpnProtocol.IKEV2_IPSEC,
                    activeEndpoint = "${entity.host}:${entity.port}",
                    activeDns = entity.dnsPrimary,
                    connectedSinceEpochMs = startedAt,
                    elapsedSeconds = 0L,
                    sessionDownloadBytes = 0L,
                    sessionUploadBytes = 0L,
                    speedHistory = emptyList(),
                    statusDetail = "${hub.displayLocation} · ${VpnProtocol.IKEV2_IPSEC.cipherLabel}"
                )
            }
            startIkev2TelemetryLoop(startedAt)
            VpnStartResult.Started
        }.getOrElse { err ->
            VpnRuntimeStore.update {
                it.copy(
                    state = VpnConnectionState.ERROR,
                    statusDetail = err.message ?: "Unable to start IPsec/IKEv2 session."
                )
            }
            VpnStartResult.Failed(err.message ?: "Unable to start IPsec/IKEv2 session.")
        }
    }

    private fun startIkev2TelemetryLoop(startedAtEpochMs: Long) {
        val preferences = AegisPreferences(appContext)
        ikev2TelemetryJob?.cancel()
        ikev2TelemetryJob = controllerScope.launch {
            var prevRx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
            var prevTx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
            var totalRx = 0L
            var totalTx = 0L
            val history = ArrayDeque<SpeedSample>(60)

            while (isActive) {
                delay(1000L)
                val currRx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
                val currTx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
                val deltaRx = (currRx - prevRx).coerceAtLeast(0L)
                val deltaTx = (currTx - prevTx).coerceAtLeast(0L)
                prevRx = currRx
                prevTx = currTx

                totalRx += deltaRx
                totalTx += deltaTx
                if (deltaRx + deltaTx > 0L) {
                    preferences.addLifetimeBytes(deltaRx + deltaTx)
                }

                if (history.size >= 60) history.removeFirst()
                history.addLast(SpeedSample(deltaRx, deltaTx))

                val peak = history.maxOfOrNull { maxOf(it.downloadBytesPerSec, it.uploadBytesPerSec) }
                    ?.coerceAtLeast(1024L) ?: 1024L
                val elapsed = ((System.currentTimeMillis() - startedAtEpochMs) / 1000L).coerceAtLeast(0L)

                VpnRuntimeStore.update {
                    it.copy(
                        elapsedSeconds = elapsed,
                        downloadBytesPerSec = deltaRx,
                        uploadBytesPerSec = deltaTx,
                        sessionDownloadBytes = totalRx,
                        sessionUploadBytes = totalTx,
                        peakRateBytesPerSec = peak,
                        speedHistory = history.toList()
                    )
                }
            }
        }
    }

    fun openSystemVpnSettings(context: Context) {
        val intent = Intent(Settings.ACTION_VPN_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }
}
