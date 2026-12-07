package com.example.vpn

import android.os.SystemClock
import com.example.data.UsCityHub
import com.example.data.UsServerProfile
import com.example.data.VpnProtocol
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Performs real asynchronous TCP/reachability round-trip latency measurements
 * against configured US endpoints or US DNS resolvers. Never synthesizes mock values.
 */
object LatencyProber {
    private const val TIMEOUT_MS = 1800

    suspend fun probeServer(profile: UsServerProfile): Int? = withContext(Dispatchers.IO) {
        val targetHost = if (profile.protocol == VpnProtocol.US_DNS_SHIELD) {
            profile.dnsPrimary.ifBlank { profile.cityHub.probeHost }
        } else {
            profile.host
        }
        val primaryPort = when (profile.protocol) {
            VpnProtocol.US_DNS_SHIELD -> 443
            VpnProtocol.IKEV2_IPSEC -> 443
            VpnProtocol.CUSTOM_TUN -> if (profile.port in listOf(80, 443, 8443, 1194)) profile.port else 443
        }
        probeHost(targetHost, primaryPort)
    }

    suspend fun probeUsHub(hub: UsCityHub): Int? = withContext(Dispatchers.IO) {
        probeHost(hub.probeHost, 443)
    }

    private fun probeHost(host: String, port: Int): Int? {
        if (host.isBlank()) return null

        // Attempt 1: TCP connect RTT on target port
        val tcpRtt = measureTcpConnect(host, port)
        if (tcpRtt != null) return tcpRtt

        // Attempt 2: Fallback to HTTPS port 443 if a custom port didn't answer TCP
        if (port != 443) {
            val fallbackRtt = measureTcpConnect(host, 443)
            if (fallbackRtt != null) return fallbackRtt
        }

        // Attempt 3: ICMP/TCP echo reachability fallback
        return runCatching {
            val start = SystemClock.elapsedRealtime()
            val address = InetAddress.getByName(host)
            if (address.isReachable(TIMEOUT_MS)) {
                (SystemClock.elapsedRealtime() - start).toInt().coerceAtLeast(1)
            } else {
                null
            }
        }.getOrNull()
    }

    private fun measureTcpConnect(host: String, port: Int): Int? {
        return runCatching {
            Socket().use { socket ->
                val start = SystemClock.elapsedRealtime()
                socket.connect(InetSocketAddress(host, port), TIMEOUT_MS)
                (SystemClock.elapsedRealtime() - start).toInt().coerceAtLeast(1)
            }
        }.getOrNull()
    }
}
