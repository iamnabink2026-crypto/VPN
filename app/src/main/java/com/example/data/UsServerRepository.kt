package com.example.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class UsServerRepository(
    private val dao: UsServerDao,
    private val preferences: AegisPreferences
) {
    val serversFlow: Flow<List<UsServerProfile>> = dao.observeAllServers()
        .map { list -> list.map { it.toDomain() } }

    val settingsFlow: Flow<AegisSettings> = preferences.settingsFlow

    /**
     * Ensures the built-in US Encrypted DNS Shield profile exists on first launch so the user
     * can test real Android VpnService immediately before adding private US gateways.
     */
    suspend fun ensureDefaultShieldProfile() {
        if (dao.count() == 0) {
            dao.upsert(
                UsServerEntity(
                    name = "US Encrypted DNS Shield",
                    cityHub = UsCityHub.ASHBURN.name,
                    protocol = VpnProtocol.US_DNS_SHIELD.name,
                    host = "1.1.1.1",
                    port = 443,
                    authMode = Ikev2AuthMode.PRE_SHARED_KEY.name,
                    username = "",
                    encryptedSecret = "",
                    peerPublicKey = "",
                    tunnelAddress = "10.215.173.1/32",
                    dnsPrimary = "1.1.1.1",
                    dnsSecondary = "9.9.9.9",
                    mtu = 1420,
                    lastLatencyMs = null,
                    isBuiltIn = true
                )
            )
        }
    }

    suspend fun saveProfile(draft: UsServerDraft, port: Int, mtu: Int): Long {
        val existing = if (draft.id > 0L) dao.getServerById(draft.id) else null
        val encryptedSecret = if (draft.secret.isNotBlank()) {
            KeystoreSecretBox.encrypt(draft.secret)
        } else {
            existing?.encryptedSecret.orEmpty()
        }

        val entity = UsServerEntity(
            id = draft.id,
            name = draft.name,
            cityHub = draft.cityHub.name,
            protocol = draft.protocol.name,
            host = draft.host,
            port = port,
            authMode = draft.authMode.name,
            username = draft.username,
            encryptedSecret = encryptedSecret,
            peerPublicKey = draft.peerPublicKey,
            tunnelAddress = draft.tunnelAddress,
            dnsPrimary = draft.dnsPrimary,
            dnsSecondary = draft.dnsSecondary,
            mtu = mtu,
            lastLatencyMs = existing?.lastLatencyMs,
            isBuiltIn = existing?.isBuiltIn ?: false,
            createdAt = existing?.createdAt ?: System.currentTimeMillis()
        )
        return dao.upsert(entity)
    }

    suspend fun getEntityById(id: Long): UsServerEntity? = dao.getServerById(id)

    suspend fun getAllEntitiesOnce(): List<UsServerEntity> = dao.getAllServersOnce()

    suspend fun decryptSecretForTunnel(entity: UsServerEntity): String =
        KeystoreSecretBox.decrypt(entity.encryptedSecret)

    suspend fun updateLatency(id: Long, latencyMs: Int?) {
        dao.updateLatency(id, latencyMs)
    }

    suspend fun deleteCustomProfile(id: Long) {
        dao.deleteCustomById(id)
    }

    suspend fun setAutoSelectFastestUs(enabled: Boolean) =
        preferences.setAutoSelectFastestUs(enabled)

    suspend fun setSelectedServerId(serverId: Long) =
        preferences.setSelectedServerId(serverId)

    suspend fun setAutoReconnectGuard(enabled: Boolean) =
        preferences.setAutoReconnectGuard(enabled)

    suspend fun setBlockIpv6Leaks(enabled: Boolean) =
        preferences.setBlockIpv6Leaks(enabled)

    suspend fun setPreferredUsDns(dns: String) =
        preferences.setPreferredUsDns(dns)

    suspend fun addLifetimeBytes(deltaBytes: Long) =
        preferences.addLifetimeBytes(deltaBytes)
}
