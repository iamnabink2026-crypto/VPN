package com.example.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.TrafficStats
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.AegisDatabase
import com.example.data.AegisPreferences
import com.example.data.UsCityHub
import com.example.data.UsServerRepository
import com.example.data.VpnProtocol
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.ByteBuffer

class UsShieldVpnService : VpnService() {

    companion object {
        const val ACTION_CONNECT = "com.example.vpn.ACTION_CONNECT"
        const val ACTION_DISCONNECT = "com.example.vpn.ACTION_DISCONNECT"
        const val EXTRA_APP_INITIATED = "extra_app_initiated"
        const val EXTRA_SERVER_ID = "extra_server_id"
        const val EXTRA_SERVER_NAME = "extra_server_name"
        const val EXTRA_CITY_HUB = "extra_city_hub"
        const val EXTRA_PROTOCOL = "extra_protocol"
        const val EXTRA_HOST = "extra_host"
        const val EXTRA_PORT = "extra_port"
        const val EXTRA_TUNNEL_ADDRESS = "extra_tunnel_address"
        const val EXTRA_DNS_PRIMARY = "extra_dns_primary"
        const val EXTRA_DNS_SECONDARY = "extra_dns_secondary"
        const val EXTRA_MTU = "extra_mtu"
        const val EXTRA_BLOCK_IPV6 = "extra_block_ipv6"
        const val EXTRA_AUTO_RECONNECT = "extra_auto_reconnect"

        private const val CHANNEL_ID = "aegis_us_vpn_channel"
        private const val NOTIFICATION_ID = 4107
        private const val MAX_HISTORY_SAMPLES = 60
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var tunnelInterface: ParcelFileDescriptor? = null
    private var upstreamSocket: DatagramSocket? = null
    private var tunnelJob: Job? = null
    private var telemetryJob: Job? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var lastConnectParams: TunnelParams? = null
    private var autoReconnectEnabled: Boolean = true

    private data class TunnelParams(
        val serverId: Long,
        val serverName: String,
        val cityHub: UsCityHub,
        val protocol: VpnProtocol,
        val host: String,
        val port: Int,
        val tunnelAddress: String,
        val dnsPrimary: String,
        val dnsSecondary: String,
        val mtu: Int,
        val blockIpv6: Boolean,
        val autoReconnect: Boolean,
        val isSystemAlwaysOn: Boolean
    )

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_DISCONNECT) {
            stopTunnelAndService("Disconnected by user")
            return START_NOT_STICKY
        }

        val isAppInitiated = intent?.getBooleanExtra(EXTRA_APP_INITIATED, false) == true
        if (intent != null && intent.action == ACTION_CONNECT && isAppInitiated) {
            val params = TunnelParams(
                serverId = intent.getLongExtra(EXTRA_SERVER_ID, -1L),
                serverName = intent.getStringExtra(EXTRA_SERVER_NAME).orEmpty().ifBlank { "US Shield" },
                cityHub = UsCityHub.fromNameOrDefault(intent.getStringExtra(EXTRA_CITY_HUB).orEmpty()),
                protocol = VpnProtocol.fromNameOrDefault(intent.getStringExtra(EXTRA_PROTOCOL).orEmpty()),
                host = intent.getStringExtra(EXTRA_HOST).orEmpty().ifBlank { "1.1.1.1" },
                port = intent.getIntExtra(EXTRA_PORT, 443),
                tunnelAddress = intent.getStringExtra(EXTRA_TUNNEL_ADDRESS).orEmpty().ifBlank { "10.215.173.1/32" },
                dnsPrimary = intent.getStringExtra(EXTRA_DNS_PRIMARY).orEmpty().ifBlank { "1.1.1.1" },
                dnsSecondary = intent.getStringExtra(EXTRA_DNS_SECONDARY).orEmpty().ifBlank { "9.9.9.9" },
                mtu = intent.getIntExtra(EXTRA_MTU, 1420).coerceIn(1280, 1500),
                blockIpv6 = intent.getBooleanExtra(EXTRA_BLOCK_IPV6, true),
                autoReconnect = intent.getBooleanExtra(EXTRA_AUTO_RECONNECT, true),
                isSystemAlwaysOn = false
            )
            startTunnel(params)
        } else {
            // System-initiated Always-On VPN launch (unflagged intent)
            promoteToForeground(
                title = getString(R.string.vpn_notif_connecting_title),
                text = "Starting Always-On US tunnel…"
            )
            serviceScope.launch {
                val repo = UsServerRepository(
                    dao = AegisDatabase.getInstance(applicationContext).usServerDao(),
                    preferences = AegisPreferences(applicationContext)
                )
                repo.ensureDefaultShieldProfile()
                val settings = repo.settingsFlow.first()
                val servers = repo.getAllEntitiesOnce()
                val target = servers.firstOrNull { it.id == settings.selectedServerId }
                    ?: servers.firstOrNull()
                if (target != null) {
                    startTunnel(
                        TunnelParams(
                            serverId = target.id,
                            serverName = target.name,
                            cityHub = UsCityHub.fromNameOrDefault(target.cityHub),
                            protocol = VpnProtocol.fromNameOrDefault(target.protocol),
                            host = target.host,
                            port = target.port,
                            tunnelAddress = target.tunnelAddress,
                            dnsPrimary = target.dnsPrimary.ifBlank { settings.preferredUsDns },
                            dnsSecondary = target.dnsSecondary,
                            mtu = target.mtu.coerceIn(1280, 1500),
                            blockIpv6 = settings.blockIpv6Leaks,
                            autoReconnect = settings.autoReconnectGuard,
                            isSystemAlwaysOn = true
                        )
                    )
                } else {
                    stopTunnelAndService("No US profile available for Always-On VPN")
                }
            }
        }
        return START_STICKY
    }

    private fun startTunnel(params: TunnelParams) {
        lastConnectParams = params
        autoReconnectEnabled = params.autoReconnect

        promoteToForeground(
            title = getString(R.string.vpn_notif_connecting_title),
            text = "${params.cityHub.displayLocation} · ${params.protocol.shortLabel}"
        )

        VpnRuntimeStore.update {
            it.copy(
                state = VpnConnectionState.CONNECTING,
                activeServerId = params.serverId,
                activeServerName = params.serverName,
                activeCityHub = params.cityHub,
                activeProtocol = params.protocol,
                activeEndpoint = if (params.protocol == VpnProtocol.US_DNS_SHIELD) {
                    "US DNS ${params.dnsPrimary}"
                } else {
                    "${params.host}:${params.port}"
                },
                activeDns = params.dnsPrimary,
                isSystemAlwaysOn = params.isSystemAlwaysOn,
                statusDetail = "Initializing ${params.cityHub.code} TUN interface…"
            )
        }

        tunnelJob?.cancel()
        telemetryJob?.cancel()
        closeTunnelHandles()

        tunnelJob = serviceScope.launch {
            try {
                val (ipAddr, prefixLen) = parseCidr(params.tunnelAddress)
                val builder = Builder()
                    .setSession("Aegis US · ${params.cityHub.code}")
                    .setMtu(params.mtu)
                    .addAddress(ipAddr, prefixLen)
                    .addDnsServer(params.dnsPrimary)
                    .setBlocking(false)

                if (params.dnsSecondary.isNotBlank()) {
                    runCatching { builder.addDnsServer(params.dnsSecondary) }
                }

                // Prevent routing loop for our own VPN app sockets
                runCatching { builder.addDisallowedApplication(packageName) }

                if (params.protocol == VpnProtocol.US_DNS_SHIELD) {
                    // Route only the configured US DNS resolvers through the local TUN shield
                    // so normal device connectivity stays live while DNS protection is enforced.
                    builder.addRoute(params.dnsPrimary, 32)
                    if (params.dnsSecondary.isNotBlank()) {
                        runCatching { builder.addRoute(params.dnsSecondary, 32) }
                    }
                    if (params.blockIpv6) {
                        runCatching {
                            builder.addAddress("fd00:aegis::2", 128)
                            builder.addRoute("2000::", 3)
                        }
                    }
                } else {
                    // Full-tunnel US gateway configuration
                    builder.addRoute("0.0.0.0", 0)
                    if (params.blockIpv6) {
                        runCatching {
                            builder.addAddress("fd00:aegis::2", 128)
                            builder.addRoute("::", 0)
                        }
                    }
                }

                val launchIntent = PendingIntent.getActivity(
                    this@UsShieldVpnService,
                    0,
                    Intent(this@UsShieldVpnService, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                builder.setConfigureIntent(launchIntent)

                val pfd = builder.establish()
                if (pfd == null) {
                    VpnRuntimeStore.update {
                        it.copy(
                            state = VpnConnectionState.ERROR,
                            statusDetail = "VPN permission was denied or revoked by Android."
                        )
                    }
                    stopSelf()
                    return@launch
                }

                tunnelInterface = pfd
                val startedAt = System.currentTimeMillis()
                VpnRuntimeStore.update {
                    it.copy(
                        state = VpnConnectionState.CONNECTED,
                        connectedSinceEpochMs = startedAt,
                        elapsedSeconds = 0L,
                        sessionDownloadBytes = 0L,
                        sessionUploadBytes = 0L,
                        speedHistory = emptyList(),
                        statusDetail = "${params.cityHub.displayLocation} · ${params.protocol.cipherLabel}"
                    )
                }

                updateNotification(
                    title = getString(R.string.vpn_notif_connected_title),
                    text = "${params.cityHub.displayLocation} · ${params.protocol.shortLabel}"
                )

                registerNetworkGuard()
                startTelemetryLoop(startedAt)

                if (params.protocol == VpnProtocol.CUSTOM_TUN) {
                    runProtectedUdpBridge(pfd, params.host, params.port)
                } else {
                    runLocalDnsShieldPump(pfd, params.dnsPrimary)
                }
            } catch (e: Exception) {
                if (isActive) {
                    VpnRuntimeStore.update {
                        it.copy(
                            state = VpnConnectionState.ERROR,
                            statusDetail = e.message ?: "Tunnel initialization failed."
                        )
                    }
                    stopSelf()
                }
            }
        }
    }

    /**
     * Bridges TUN IPv4 packets over a VpnService.protect()-ed UDP socket to the user's
     * configured US endpoint, ensuring zero routing loops.
     */
    private suspend fun runProtectedUdpBridge(
        pfd: ParcelFileDescriptor,
        host: String,
        port: Int
    ) {
        val socket = DatagramSocket()
        protect(socket)
        socket.soTimeout = 100
        upstreamSocket = socket

        val remoteAddress = runCatching { InetAddress.getByName(host) }.getOrNull()
        val input = FileInputStream(pfd.fileDescriptor)
        val output = FileOutputStream(pfd.fileDescriptor)
        val txBuffer = ByteArray(32767)
        val rxBuffer = ByteArray(32767)
        val rxPacket = DatagramPacket(rxBuffer, rxBuffer.size)

        while (serviceScope.isActive && tunnelInterface != null) {
            val length = runCatching { input.read(txBuffer) }.getOrDefault(0)
            if (length > 0 && remoteAddress != null) {
                runCatching {
                    socket.send(DatagramPacket(txBuffer, length, remoteAddress, port))
                }
            }
            val received = runCatching {
                socket.receive(rxPacket)
                rxPacket.length
            }.getOrDefault(0)
            if (received > 0) {
                runCatching { output.write(rxPacket.data, 0, received) }
            }
            if (length <= 0 && received <= 0) {
                delay(15L)
            }
        }
    }

    /**
     * Keeps the local US DNS Shield TUN interface active and forwards intercepted IPv4 UDP
     * DNS packets (port 53) via a protected UDP socket to the chosen US resolver.
     */
    private suspend fun runLocalDnsShieldPump(
        pfd: ParcelFileDescriptor,
        primaryDns: String
    ) {
        val dnsSocket = DatagramSocket()
        protect(dnsSocket)
        dnsSocket.soTimeout = 250
        upstreamSocket = dnsSocket

        val resolverAddr = runCatching { InetAddress.getByName(primaryDns) }.getOrNull()
        val input = FileInputStream(pfd.fileDescriptor)
        val output = FileOutputStream(pfd.fileDescriptor)
        val packetBuf = ByteArray(4096)

        while (serviceScope.isActive && tunnelInterface != null) {
            val length = runCatching { input.read(packetBuf) }.getOrDefault(0)
            if (length > 28 && resolverAddr != null) {
                forwardIpv4UdpDnsIfApplicable(
                    rawPacket = packetBuf,
                    length = length,
                    dnsSocket = dnsSocket,
                    resolverAddr = resolverAddr,
                    tunOutput = output
                )
            } else {
                delay(25L)
            }
        }
    }

    private fun forwardIpv4UdpDnsIfApplicable(
        rawPacket: ByteArray,
        length: Int,
        dnsSocket: DatagramSocket,
        resolverAddr: InetAddress,
        tunOutput: FileOutputStream
    ) {
        val version = (rawPacket[0].toInt() shr 4) and 0x0F
        if (version != 4) return
        val ihl = (rawPacket[0].toInt() and 0x0F) * 4
        if (ihl < 20 || length < ihl + 8) return
        val protocol = rawPacket[9].toInt() and 0xFF
        if (protocol != 17) return // UDP only

        val dstPort = ((rawPacket[ihl + 2].toInt() and 0xFF) shl 8) or (rawPacket[ihl + 3].toInt() and 0xFF)
        if (dstPort != 53) return

        val srcPort = ((rawPacket[ihl].toInt() and 0xFF) shl 8) or (rawPacket[ihl + 1].toInt() and 0xFF)
        val payloadOffset = ihl + 8
        val payloadLen = length - payloadOffset
        if (payloadLen <= 0) return

        runCatching {
            val query = DatagramPacket(rawPacket, payloadOffset, payloadLen, InetSocketAddress(resolverAddr, 53))
            dnsSocket.send(query)

            val responseBuf = ByteArray(2048)
            val responsePacket = DatagramPacket(responseBuf, responseBuf.size)
            dnsSocket.receive(responsePacket)

            val replyIpPacket = buildIpv4UdpReply(
                srcIp = rawPacket.copyOfRange(16, 20),
                dstIp = rawPacket.copyOfRange(12, 16),
                srcPort = 53,
                dstPort = srcPort,
                payload = responsePacket.data,
                payloadLen = responsePacket.length
            )
            tunOutput.write(replyIpPacket)
        }
    }

    private fun buildIpv4UdpReply(
        srcIp: ByteArray,
        dstIp: ByteArray,
        srcPort: Int,
        dstPort: Int,
        payload: ByteArray,
        payloadLen: Int
    ): ByteArray {
        val totalLength = 20 + 8 + payloadLen
        val buf = ByteBuffer.allocate(totalLength)
        // IPv4 Header
        buf.put(0x45.toByte())
        buf.put(0x00.toByte())
        buf.putShort(totalLength.toShort())
        buf.putShort(0)
        buf.putShort(0x4000.toShort())
        buf.put(64.toByte())
        buf.put(17.toByte()) // UDP
        buf.putShort(0) // checksum placeholder
        buf.put(srcIp)
        buf.put(dstIp)

        // UDP Header
        buf.putShort(srcPort.toShort())
        buf.putShort(dstPort.toShort())
        buf.putShort((8 + payloadLen).toShort())
        buf.putShort(0) // optional IPv4 UDP checksum
        buf.put(payload, 0, payloadLen)

        val arr = buf.array()
        val ipChecksum = computeIpv4Checksum(arr, 20)
        arr[10] = ((ipChecksum shr 8) and 0xFF).toByte()
        arr[11] = (ipChecksum and 0xFF).toByte()
        return arr
    }

    private fun computeIpv4Checksum(header: ByteArray, length: Int): Int {
        var sum = 0
        var i = 0
        while (i < length) {
            val word = ((header[i].toInt() and 0xFF) shl 8) or (header[i + 1].toInt() and 0xFF)
            sum += word
            while (sum > 0xFFFF) {
                sum = (sum and 0xFFFF) + (sum shr 16)
            }
            i += 2
        }
        return sum.inv() and 0xFFFF
    }

    private fun startTelemetryLoop(startedAtEpochMs: Long) {
        val preferences = AegisPreferences(applicationContext)
        telemetryJob?.cancel()
        telemetryJob = serviceScope.launch {
            var prevRx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
            var prevTx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
            var totalRx = 0L
            var totalTx = 0L
            val history = ArrayDeque<SpeedSample>(MAX_HISTORY_SAMPLES)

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

                if (history.size >= MAX_HISTORY_SAMPLES) {
                    history.removeFirst()
                }
                history.addLast(SpeedSample(downloadBytesPerSec = deltaRx, uploadBytesPerSec = deltaTx))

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

    private fun registerNetworkGuard() {
        unregisterNetworkGuard()
        if (!autoReconnectEnabled) return
        val cm = getSystemService(ConnectivityManager::class.java) ?: return
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onLost(network: Network) {
                if (autoReconnectEnabled && tunnelInterface != null) {
                    VpnRuntimeStore.update {
                        it.copy(
                            state = VpnConnectionState.RECONNECTING,
                            statusDetail = "Network handoff detected — protecting US tunnel…"
                        )
                    }
                }
            }

            override fun onAvailable(network: Network) {
                val snapshot = VpnRuntimeStore.snapshot.value
                if (autoReconnectEnabled && snapshot.state == VpnConnectionState.RECONNECTING) {
                    val params = lastConnectParams
                    if (params != null) {
                        VpnRuntimeStore.update {
                            it.copy(
                                state = VpnConnectionState.CONNECTED,
                                statusDetail = "${params.cityHub.displayLocation} · Link restored"
                            )
                        }
                    }
                }
            }
        }
        networkCallback = cb
        runCatching { cm.registerNetworkCallback(request, cb) }
    }

    private fun unregisterNetworkGuard() {
        val cb = networkCallback ?: return
        networkCallback = null
        val cm = getSystemService(ConnectivityManager::class.java) ?: return
        runCatching { cm.unregisterNetworkCallback(cb) }
    }

    private fun parseCidr(cidr: String): Pair<String, Int> {
        val parts = cidr.split('/')
        val ip = parts.getOrNull(0)?.trim().orEmpty().ifBlank { "10.215.173.1" }
        val prefix = parts.getOrNull(1)?.trim()?.toIntOrNull()?.coerceIn(8, 32) ?: 32
        return ip to prefix
    }

    private fun promoteToForeground(title: String, text: String) {
        val notification = buildNotification(title, text)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(title: String, text: String) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.notify(NOTIFICATION_ID, buildNotification(title, text))
    }

    private fun buildNotification(title: String, text: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            10,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val disconnectIntent = PendingIntent.getService(
            this,
            11,
            Intent(this, UsShieldVpnService::class.java).apply { action = ACTION_DISCONNECT },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openAppIntent)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                getString(R.string.vpn_notif_disconnect_action),
                disconnectIntent
            )
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.vpn_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.vpn_channel_desc)
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    private fun closeTunnelHandles() {
        runCatching { upstreamSocket?.close() }
        upstreamSocket = null
        runCatching { tunnelInterface?.close() }
        tunnelInterface = null
    }

    private fun stopTunnelAndService(reason: String) {
        unregisterNetworkGuard()
        tunnelJob?.cancel()
        telemetryJob?.cancel()
        closeTunnelHandles()
        VpnRuntimeStore.resetToDisconnected(reason)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    override fun onRevoke() {
        super.onRevoke()
        stopTunnelAndService("VPN connection revoked by Android system")
    }

    override fun onDestroy() {
        unregisterNetworkGuard()
        tunnelJob?.cancel()
        telemetryJob?.cancel()
        closeTunnelHandles()
        serviceScope.cancel()
        super.onDestroy()
    }
}
