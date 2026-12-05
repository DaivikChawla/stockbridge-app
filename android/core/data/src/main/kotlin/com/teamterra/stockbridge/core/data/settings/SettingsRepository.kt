package com.teamterra.stockbridge.core.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.teamterra.stockbridge.core.network.ApiEndpoint
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** App settings in DataStore. It is also the [ApiEndpoint]: every call reads the current environment. */
class SettingsRepository(private val dataStore: DataStore<Preferences>, private val defaults: AppDefaults) : ApiEndpoint {
    val settings: Flow<AppSettings> =
        dataStore.data.map { prefs ->
            AppSettings(
                environment = prefs[ENVIRONMENT]?.let { runCatching { EnvironmentId.valueOf(it) }.getOrNull() } ?: EnvironmentId.Local,
                localUrl = prefs[LOCAL_URL] ?: defaults.localUrl,
                azureUrl = defaults.azureUrl,
                demoMode = prefs[DEMO_MODE] ?: false,
                theme = prefs[THEME]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: defaults.theme,
            )
        }

    override suspend fun baseUrl(): String = settings.first().baseUrl

    suspend fun setEnvironment(id: EnvironmentId) = dataStore.edit { it[ENVIRONMENT] = id.name }

    suspend fun setLocalUrl(url: String) = dataStore.edit { it[LOCAL_URL] = url.trim().trimEnd('/') }

    suspend fun setDemoMode(on: Boolean) = dataStore.edit { it[DEMO_MODE] = on }

    suspend fun setTheme(mode: ThemeMode) = dataStore.edit { it[THEME] = mode.name }

    private companion object {
        val ENVIRONMENT = stringPreferencesKey("environment")
        val LOCAL_URL = stringPreferencesKey("local_url")
        val DEMO_MODE = booleanPreferencesKey("demo_mode")
        val THEME = stringPreferencesKey("theme")
    }
}
