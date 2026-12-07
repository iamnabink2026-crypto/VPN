package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.aegisDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "aegis_us_preferences"
)

data class AegisSettings(
    val autoSelectFastestUs: Boolean = true,
    val selectedServerId: Long? = null,
    val autoReconnectGuard: Boolean = true,
    val blockIpv6Leaks: Boolean = true,
    val preferredUsDns: String = "1.1.1.1",
    val totalLifetimeBytes: Long = 0L
)

class AegisPreferences(private val context: Context) {
    private object Keys {
        val AUTO_FASTEST_US = booleanPreferencesKey("auto_fastest_us")
        val SELECTED_SERVER_ID = longPreferencesKey("selected_server_id")
        val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect_guard")
        val BLOCK_IPV6_LEAKS = booleanPreferencesKey("block_ipv6_leaks")
        val PREFERRED_US_DNS = stringPreferencesKey("preferred_us_dns")
        val LIFETIME_BYTES = longPreferencesKey("lifetime_bytes")
    }

    val settingsFlow: Flow<AegisSettings> = context.aegisDataStore.data.map { prefs ->
        AegisSettings(
            autoSelectFastestUs = prefs[Keys.AUTO_FASTEST_US] ?: true,
            selectedServerId = prefs[Keys.SELECTED_SERVER_ID],
            autoReconnectGuard = prefs[Keys.AUTO_RECONNECT] ?: true,
            blockIpv6Leaks = prefs[Keys.BLOCK_IPV6_LEAKS] ?: true,
            preferredUsDns = prefs[Keys.PREFERRED_US_DNS] ?: "1.1.1.1",
            totalLifetimeBytes = prefs[Keys.LIFETIME_BYTES] ?: 0L
        )
    }

    suspend fun setAutoSelectFastestUs(enabled: Boolean) {
        context.aegisDataStore.edit { it[Keys.AUTO_FASTEST_US] = enabled }
    }

    suspend fun setSelectedServerId(serverId: Long) {
        context.aegisDataStore.edit {
            it[Keys.SELECTED_SERVER_ID] = serverId
            it[Keys.AUTO_FASTEST_US] = false
        }
    }

    suspend fun setAutoReconnectGuard(enabled: Boolean) {
        context.aegisDataStore.edit { it[Keys.AUTO_RECONNECT] = enabled }
    }

    suspend fun setBlockIpv6Leaks(enabled: Boolean) {
        context.aegisDataStore.edit { it[Keys.BLOCK_IPV6_LEAKS] = enabled }
    }

    suspend fun setPreferredUsDns(dns: String) {
        context.aegisDataStore.edit { it[Keys.PREFERRED_US_DNS] = dns }
    }

    suspend fun addLifetimeBytes(deltaBytes: Long) {
        if (deltaBytes <= 0L) return
        context.aegisDataStore.edit {
            val current = it[Keys.LIFETIME_BYTES] ?: 0L
            it[Keys.LIFETIME_BYTES] = current + deltaBytes
        }
    }
}
