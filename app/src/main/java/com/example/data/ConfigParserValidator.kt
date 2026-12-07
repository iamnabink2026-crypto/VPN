package com.example.data

sealed interface ConfigValidationResult {
    data class Valid(val normalized: UsServerDraft, val parsedPort: Int, val parsedMtu: Int) : ConfigValidationResult
    data class Invalid(val fieldErrors: Map<String, String>) : ConfigValidationResult
}

sealed interface ConfImportResult {
    data class Success(val draft: UsServerDraft) : ConfImportResult
    data class Failure(val reason: String) : ConfImportResult
}

object ConfigParserValidator {
    private val IPV4_REGEX = Regex(
        "^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$"
    )
    private val HOSTNAME_REGEX = Regex(
        "^(?=.{1,253}$)(?:[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?\\.)+[a-zA-Z]{2,63}$"
    )
    private val CIDR_REGEX = Regex(
        "^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)/(3[0-2]|[12]?\\d)$"
    )

    private val BLOCKED_HOSTS = setOf("localhost", "127.0.0.1", "0.0.0.0", "169.254.169.254")

    fun validateDraft(draft: UsServerDraft, hasExistingSecret: Boolean = false): ConfigValidationResult {
        val errors = mutableMapOf<String, String>()

        val name = draft.name.trim()
        if (name.length < 2 || name.length > 48) {
            errors["name"] = "Server label must be 2–48 characters."
        }

        val host = draft.host.trim()
        if (!isValidPublicHost(host)) {
            errors["host"] = "Enter a valid US server domain or public IPv4 address."
        }

        val portInt = draft.port.trim().toIntOrNull()
        if (portInt == null || portInt !in 1..65535) {
            errors["port"] = "Port must be between 1 and 65535."
        }

        val mtuInt = draft.mtu.trim().toIntOrNull()
        if (mtuInt == null || mtuInt !in 1280..1500) {
            errors["mtu"] = "MTU must be between 1280 and 1500."
        }

        val dnsPrimary = draft.dnsPrimary.trim()
        if (!IPV4_REGEX.matches(dnsPrimary)) {
            errors["dnsPrimary"] = "Enter a valid IPv4 DNS address (e.g. 1.1.1.1)."
        }

        val dnsSecondary = draft.dnsSecondary.trim()
        if (dnsSecondary.isNotEmpty() && !IPV4_REGEX.matches(dnsSecondary)) {
            errors["dnsSecondary"] = "Secondary DNS must be a valid IPv4 address."
        }

        when (draft.protocol) {
            VpnProtocol.IKEV2_IPSEC -> {
                if (draft.username.trim().isEmpty()) {
                    errors["username"] = if (draft.authMode == Ikev2AuthMode.PRE_SHARED_KEY) {
                        "Enter local identity (e.g. aegis-us-client)."
                    } else {
                        "Enter your IKEv2 username."
                    }
                }
                if (draft.secret.isBlank() && !hasExistingSecret) {
                    errors["secret"] = if (draft.authMode == Ikev2AuthMode.PRE_SHARED_KEY) {
                        "Enter the IKEv2 Pre-Shared Key."
                    } else {
                        "Enter the IKEv2 password."
                    }
                }
            }

            VpnProtocol.CUSTOM_TUN -> {
                val tunnelAddress = draft.tunnelAddress.trim()
                if (!CIDR_REGEX.matches(tunnelAddress)) {
                    errors["tunnelAddress"] = "Use IPv4 CIDR notation (e.g. 10.8.0.2/32)."
                }
                if (draft.peerPublicKey.trim().length < 16) {
                    errors["peerPublicKey"] = "Enter the server peer public key."
                }
                if (draft.secret.isBlank() && !hasExistingSecret) {
                    errors["secret"] = "Enter your client private key."
                }
            }

            VpnProtocol.US_DNS_SHIELD -> Unit
        }

        if (errors.isNotEmpty()) {
            return ConfigValidationResult.Invalid(errors)
        }

        return ConfigValidationResult.Valid(
            normalized = draft.copy(
                name = name,
                host = host,
                port = portInt.toString(),
                mtu = mtuInt.toString(),
                username = draft.username.trim(),
                peerPublicKey = draft.peerPublicKey.trim(),
                tunnelAddress = draft.tunnelAddress.trim(),
                dnsPrimary = dnsPrimary,
                dnsSecondary = dnsSecondary
            ),
            parsedPort = portInt!!,
            parsedMtu = mtuInt!!
        )
    }

    /**
     * Parses a standard WireGuard-compatible .conf file into a validated draft
     * ready for user review and encrypted storage.
     */
    fun parseWireGuardConf(rawText: String, fallbackName: String = "Imported US Node"): ConfImportResult {
        if (rawText.isBlank()) {
            return ConfImportResult.Failure("Configuration file is empty.")
        }
        if (rawText.length > 32_768) {
            return ConfImportResult.Failure("Configuration file exceeds safe size limit (32 KB).")
        }

        var currentSection = ""
        var privateKey = ""
        var address = "10.8.0.2/32"
        var dnsPrimary = "1.1.1.1"
        var dnsSecondary = "9.9.9.9"
        var mtu = "1420"
        var peerPublicKey = ""
        var host = ""
        var port = "51820"

        rawText.lineSequence().forEach { rawLine ->
            val line = rawLine.substringBefore('#').trim()
            if (line.isEmpty()) return@forEach

            if (line.startsWith("[") && line.endsWith("]")) {
                currentSection = line.substring(1, line.length - 1).trim().lowercase()
                return@forEach
            }

            val eqIdx = line.indexOf('=')
            if (eqIdx <= 0) return@forEach
            val key = line.substring(0, eqIdx).trim().lowercase()
            val value = line.substring(eqIdx + 1).trim()

            when (currentSection) {
                "interface" -> when (key) {
                    "privatekey" -> privateKey = value
                    "address" -> {
                        val firstIpv4 = value.split(',')
                            .map { it.trim() }
                            .firstOrNull { CIDR_REGEX.matches(it) }
                        if (firstIpv4 != null) address = firstIpv4
                    }
                    "dns" -> {
                        val ipv4Dns = value.split(',')
                            .map { it.trim() }
                            .filter { IPV4_REGEX.matches(it) }
                        if (ipv4Dns.isNotEmpty()) dnsPrimary = ipv4Dns[0]
                        if (ipv4Dns.size > 1) dnsSecondary = ipv4Dns[1]
                    }
                    "mtu" -> {
                        val parsed = value.toIntOrNull()
                        if (parsed != null && parsed in 1280..1500) mtu = parsed.toString()
                    }
                }

                "peer" -> when (key) {
                    "publickey" -> peerPublicKey = value
                    "endpoint" -> {
                        val lastColon = value.lastIndexOf(':')
                        if (lastColon > 0 && lastColon < value.length - 1) {
                            host = value.substring(0, lastColon).trim().removePrefix("[").removeSuffix("]")
                            port = value.substring(lastColon + 1).trim()
                        } else {
                            host = value.trim()
                        }
                    }
                }
            }
        }

        if (host.isBlank() && peerPublicKey.isBlank() && privateKey.isBlank()) {
            return ConfImportResult.Failure(
                "Could not find [Interface] or [Peer] fields. Please import a valid .conf file."
            )
        }

        val inferredCity = inferUsCityFromNameOrHost("$fallbackName $host")
        val cleanName = fallbackName
            .removeSuffix(".conf")
            .replace('_', ' ')
            .replace('-', ' ')
            .trim()
            .take(40)
            .ifBlank { "${inferredCity.cityName} US Tunnel" }

        return ConfImportResult.Success(
            UsServerDraft(
                name = cleanName,
                cityHub = inferredCity,
                protocol = VpnProtocol.CUSTOM_TUN,
                host = host,
                port = port,
                secret = privateKey,
                peerPublicKey = peerPublicKey,
                tunnelAddress = address,
                dnsPrimary = dnsPrimary,
                dnsSecondary = dnsSecondary,
                mtu = mtu
            )
        )
    }

    fun isValidPublicHost(host: String): Boolean {
        if (host.isBlank()) return false
        val lower = host.lowercase()
        if (lower in BLOCKED_HOSTS) return false
        return IPV4_REGEX.matches(host) || HOSTNAME_REGEX.matches(host)
    }

    fun isValidIpv4(value: String): Boolean = IPV4_REGEX.matches(value.trim())

    private fun inferUsCityFromNameOrHost(text: String): UsCityHub {
        val lower = text.lowercase()
        return when {
            lower.contains("nyc") || lower.contains("newyork") || lower.contains("new-york") -> UsCityHub.NEW_YORK
            lower.contains("iad") || lower.contains("ashburn") || lower.contains("virginia") -> UsCityHub.ASHBURN
            lower.contains("ord") || lower.contains("chicago") -> UsCityHub.CHICAGO
            lower.contains("dfw") || lower.contains("dallas") || lower.contains("texas") -> UsCityHub.DALLAS
            lower.contains("sea") || lower.contains("seattle") -> UsCityHub.SEATTLE
            lower.contains("lax") || lower.contains("losangeles") || lower.contains("la-") -> UsCityHub.LOS_ANGELES
            else -> UsCityHub.NEW_YORK
        }
    }
}
