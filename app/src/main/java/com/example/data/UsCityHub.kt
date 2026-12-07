package com.example.data

enum class UsCityHub(
    val code: String,
    val cityName: String,
    val stateCode: String,
    val regionLabel: String,
    val mapX: Float,
    val mapY: Float,
    val probeHost: String
) {
    NEW_YORK(
        code = "US-NYC",
        cityName = "New York",
        stateCode = "NY",
        regionLabel = "US East · Metro",
        mapX = 0.80f,
        mapY = 0.34f,
        probeHost = "1.1.1.1"
    ),
    ASHBURN(
        code = "US-IAD",
        cityName = "Ashburn",
        stateCode = "VA",
        regionLabel = "US East · Core",
        mapX = 0.76f,
        mapY = 0.45f,
        probeHost = "9.9.9.9"
    ),
    CHICAGO(
        code = "US-ORD",
        cityName = "Chicago",
        stateCode = "IL",
        regionLabel = "US Midwest",
        mapX = 0.62f,
        mapY = 0.38f,
        probeHost = "8.8.8.8"
    ),
    DALLAS(
        code = "US-DFW",
        cityName = "Dallas",
        stateCode = "TX",
        regionLabel = "US Central",
        mapX = 0.50f,
        mapY = 0.68f,
        probeHost = "1.0.0.1"
    ),
    SEATTLE(
        code = "US-SEA",
        cityName = "Seattle",
        stateCode = "WA",
        regionLabel = "US Northwest",
        mapX = 0.19f,
        mapY = 0.18f,
        probeHost = "8.8.4.4"
    ),
    LOS_ANGELES(
        code = "US-LAX",
        cityName = "Los Angeles",
        stateCode = "CA",
        regionLabel = "US West",
        mapX = 0.21f,
        mapY = 0.58f,
        probeHost = "1.1.1.1"
    );

    val displayLocation: String
        get() = "$cityName, $stateCode"

    companion object {
        fun fromNameOrDefault(name: String): UsCityHub =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: NEW_YORK
    }
}

enum class VpnProtocol(
    val shortLabel: String,
    val cipherLabel: String,
    val description: String
) {
    IKEV2_IPSEC(
        shortLabel = "IKEv2 / IPsec",
        cipherLabel = "AES-256-GCM · SHA-256",
        description = "Native Android OS IPsec/IKEv2 encrypted tunnel (Android 11+)"
    ),
    CUSTOM_TUN(
        shortLabel = "Custom US TUN",
        cipherLabel = "ChaCha20-Poly1305 · Curve25519",
        description = "Custom US gateway profile & WireGuard-format .conf tunnel"
    ),
    US_DNS_SHIELD(
        shortLabel = "US DNS Shield",
        cipherLabel = "TUN · Encrypted US DNS",
        description = "Built-in Android VpnService local privacy tunnel with US resolvers"
    );

    companion object {
        fun fromNameOrDefault(name: String): VpnProtocol =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: US_DNS_SHIELD
    }
}

enum class Ikev2AuthMode(val label: String) {
    PRE_SHARED_KEY("Pre-Shared Key (PSK)"),
    USERNAME_PASSWORD("Username & Password");

    companion object {
        fun fromNameOrDefault(name: String): Ikev2AuthMode =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: PRE_SHARED_KEY
    }
}
