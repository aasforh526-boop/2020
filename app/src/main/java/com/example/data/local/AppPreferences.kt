package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "rawprint_settings")

data class BridgeSettings(
    val serviceEnabled: Boolean = true,
    val autoStartOnBoot: Boolean = true,
    val tcpPort: Int = 9100,
    val httpPort: Int = 40213
)

class AppPreferences(private val context: Context) {
    private object Keys {
        val SERVICE_ENABLED = booleanPreferencesKey("service_enabled")
        val AUTO_START_BOOT = booleanPreferencesKey("auto_start_boot")
        val TCP_PORT = intPreferencesKey("tcp_port")
        val HTTP_PORT = intPreferencesKey("http_port")
    }

    val settingsFlow: Flow<BridgeSettings> = context.dataStore.data.map { prefs ->
        BridgeSettings(
            serviceEnabled = prefs[Keys.SERVICE_ENABLED] ?: true,
            autoStartOnBoot = prefs[Keys.AUTO_START_BOOT] ?: true,
            tcpPort = prefs[Keys.TCP_PORT] ?: 9100,
            httpPort = prefs[Keys.HTTP_PORT] ?: 40213
        )
    }

    suspend fun getSettingsOnce(): BridgeSettings = settingsFlow.first()

    suspend fun setServiceEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SERVICE_ENABLED] = enabled }
    }

    suspend fun setAutoStartOnBoot(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_START_BOOT] = enabled }
    }

    suspend fun updatePorts(tcpPort: Int, httpPort: Int) {
        context.dataStore.edit {
            it[Keys.TCP_PORT] = tcpPort.coerceIn(1024, 65535)
            it[Keys.HTTP_PORT] = httpPort.coerceIn(1024, 65535)
        }
    }
}
