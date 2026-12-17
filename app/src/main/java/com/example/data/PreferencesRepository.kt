package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

private val Context.pulseGateDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "pulsegate_settings"
)

class PreferencesRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val cacheFile: File
        get() = File(context.filesDir, "vpngate_servers_cache.json")

    private object Keys {
        val HAS_COMPLETED_SETUP = booleanPreferencesKey("has_completed_setup")
        val SELECTED_COUNTRY_CODE = stringPreferencesKey("selected_country_code")
        val SELECTED_COUNTRY_NAME = stringPreferencesKey("selected_country_name")
        val AUTO_FAILOVER_ENABLED = booleanPreferencesKey("auto_failover_enabled")
        val STRICT_LATENCY_PROBE = booleanPreferencesKey("strict_latency_probe")
        val DARK_THEME_ENABLED = booleanPreferencesKey("dark_theme_enabled")
    }

    val userPreferencesFlow: Flow<UserPreferences> = context.pulseGateDataStore.data.map { prefs ->
        UserPreferences(
            hasCompletedSetup = prefs[Keys.HAS_COMPLETED_SETUP] ?: false,
            selectedCountryCode = prefs[Keys.SELECTED_COUNTRY_CODE] ?: UserPreferences.COUNTRY_AUTO,
            selectedCountryName = prefs[Keys.SELECTED_COUNTRY_NAME] ?: "Fastest Global",
            autoFailoverEnabled = prefs[Keys.AUTO_FAILOVER_ENABLED] ?: true,
            strictLatencyProbe = prefs[Keys.STRICT_LATENCY_PROBE] ?: true,
            darkThemeEnabled = prefs[Keys.DARK_THEME_ENABLED] ?: true
        )
    }

    suspend fun getSnapshot(): UserPreferences = userPreferencesFlow.first()

    suspend fun saveInitialCountry(countryCode: String, countryName: String) {
        context.pulseGateDataStore.edit { prefs ->
            prefs[Keys.HAS_COMPLETED_SETUP] = true
            prefs[Keys.SELECTED_COUNTRY_CODE] = countryCode
            prefs[Keys.SELECTED_COUNTRY_NAME] = countryName
        }
    }

    suspend fun setSelectedCountry(countryCode: String, countryName: String) {
        context.pulseGateDataStore.edit { prefs ->
            prefs[Keys.SELECTED_COUNTRY_CODE] = countryCode
            prefs[Keys.SELECTED_COUNTRY_NAME] = countryName
        }
    }

    suspend fun setAutoFailoverEnabled(enabled: Boolean) {
        context.pulseGateDataStore.edit { prefs ->
            prefs[Keys.AUTO_FAILOVER_ENABLED] = enabled
        }
    }

    suspend fun setStrictLatencyProbe(enabled: Boolean) {
        context.pulseGateDataStore.edit { prefs ->
            prefs[Keys.STRICT_LATENCY_PROBE] = enabled
        }
    }

    suspend fun setDarkThemeEnabled(enabled: Boolean) {
        context.pulseGateDataStore.edit { prefs ->
            prefs[Keys.DARK_THEME_ENABLED] = enabled
        }
    }

    suspend fun saveCachedDirectory(directory: CachedDirectory) = withContext(Dispatchers.IO) {
        runCatching {
            cacheFile.writeText(json.encodeToString(directory))
        }
    }

    suspend fun loadCachedDirectory(): CachedDirectory? = withContext(Dispatchers.IO) {
        runCatching {
            if (!cacheFile.exists()) return@withContext null
            json.decodeFromString<CachedDirectory>(cacheFile.readText())
        }.getOrNull()
    }
}
