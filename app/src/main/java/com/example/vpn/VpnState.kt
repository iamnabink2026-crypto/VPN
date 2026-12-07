package com.example.vpn

import com.example.data.UsCityHub
import com.example.data.VpnProtocol
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

enum class VpnConnectionState {
    DISCONNECTED,
    PREPARING,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    ERROR
}

data class SpeedSample(
    val downloadBytesPerSec: Long,
    val uploadBytesPerSec: Long
)

data class VpnRuntimeSnapshot(
    val state: VpnConnectionState = VpnConnectionState.DISCONNECTED,
    val activeServerId: Long? = null,
    val activeServerName: String = "",
    val activeCityHub: UsCityHub = UsCityHub.ASHBURN,
    val activeProtocol: VpnProtocol = VpnProtocol.US_DNS_SHIELD,
    val activeEndpoint: String = "",
    val activeDns: String = "1.1.1.1",
    val isSystemAlwaysOn: Boolean = false,
    val connectedSinceEpochMs: Long? = null,
    val elapsedSeconds: Long = 0L,
    val downloadBytesPerSec: Long = 0L,
    val uploadBytesPerSec: Long = 0L,
    val sessionDownloadBytes: Long = 0L,
    val sessionUploadBytes: Long = 0L,
    val peakRateBytesPerSec: Long = 1024L,
    val speedHistory: List<SpeedSample> = emptyList(),
    val statusDetail: String = ""
)

object VpnRuntimeStore {
    private val _snapshot = MutableStateFlow(VpnRuntimeSnapshot())
    val snapshot: StateFlow<VpnRuntimeSnapshot> = _snapshot.asStateFlow()

    fun update(transform: (VpnRuntimeSnapshot) -> VpnRuntimeSnapshot) {
        _snapshot.update(transform)
    }

    fun resetToDisconnected(detail: String = "") {
        _snapshot.update {
            VpnRuntimeSnapshot(
                state = VpnConnectionState.DISCONNECTED,
                statusDetail = detail
            )
        }
    }
}

object TelemetryFormatter {
    fun formatRate(bytesPerSec: Long): String {
        val safe = bytesPerSec.coerceAtLeast(0L).toDouble()
        return when {
            safe >= 1_048_576.0 -> String.format(Locale.US, "%.2f MB/s", safe / 1_048_576.0)
            safe >= 1_024.0 -> String.format(Locale.US, "%.1f KB/s", safe / 1_024.0)
            else -> String.format(Locale.US, "%.0f B/s", safe)
        }
    }

    fun formatBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L).toDouble()
        return when {
            safe >= 1_073_741_824.0 -> String.format(Locale.US, "%.2f GB", safe / 1_073_741_824.0)
            safe >= 1_048_576.0 -> String.format(Locale.US, "%.1f MB", safe / 1_048_576.0)
            safe >= 1_024.0 -> String.format(Locale.US, "%.1f KB", safe / 1_024.0)
            else -> String.format(Locale.US, "%.0f B", safe)
        }
    }

    fun formatDuration(totalSeconds: Long): String {
        val s = totalSeconds.coerceAtLeast(0L)
        val hours = s / 3600
        val minutes = (s % 3600) / 60
        val seconds = s % 60
        return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    }
}
