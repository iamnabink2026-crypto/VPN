package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "us_servers")
data class UsServerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val cityHub: String,
    val protocol: String,
    val host: String,
    val port: Int,
    val authMode: String,
    val username: String,
    val encryptedSecret: String,
    val peerPublicKey: String,
    val tunnelAddress: String,
    val dnsPrimary: String,
    val dnsSecondary: String,
    val mtu: Int,
    val lastLatencyMs: Int? = null,
    val isBuiltIn: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

data class UsServerProfile(
    val id: Long,
    val name: String,
    val cityHub: UsCityHub,
    val protocol: VpnProtocol,
    val host: String,
    val port: Int,
    val authMode: Ikev2AuthMode,
    val username: String,
    val hasStoredSecret: Boolean,
    val peerPublicKey: String,
    val tunnelAddress: String,
    val dnsPrimary: String,
    val dnsSecondary: String,
    val mtu: Int,
    val lastLatencyMs: Int?,
    val isBuiltIn: Boolean
) {
    val endpointDisplay: String
        get() = if (protocol == VpnProtocol.US_DNS_SHIELD) {
            "DNS $dnsPrimary / $dnsSecondary"
        } else {
            "$host:$port"
        }
}

data class UsServerDraft(
    val id: Long = 0L,
    val name: String = "",
    val cityHub: UsCityHub = UsCityHub.NEW_YORK,
    val protocol: VpnProtocol = VpnProtocol.IKEV2_IPSEC,
    val host: String = "",
    val port: String = "500",
    val authMode: Ikev2AuthMode = Ikev2AuthMode.PRE_SHARED_KEY,
    val username: String = "",
    val secret: String = "",
    val peerPublicKey: String = "",
    val tunnelAddress: String = "10.8.0.2/32",
    val dnsPrimary: String = "1.1.1.1",
    val dnsSecondary: String = "9.9.9.9",
    val mtu: String = "1420"
)

fun UsServerEntity.toDomain(): UsServerProfile = UsServerProfile(
    id = id,
    name = name,
    cityHub = UsCityHub.fromNameOrDefault(cityHub),
    protocol = VpnProtocol.fromNameOrDefault(protocol),
    host = host,
    port = port,
    authMode = Ikev2AuthMode.fromNameOrDefault(authMode),
    username = username,
    hasStoredSecret = KeystoreSecretBox.hasEncryptedPayload(encryptedSecret),
    peerPublicKey = peerPublicKey,
    tunnelAddress = tunnelAddress,
    dnsPrimary = dnsPrimary,
    dnsSecondary = dnsSecondary,
    mtu = mtu,
    lastLatencyMs = lastLatencyMs,
    isBuiltIn = isBuiltIn
)
