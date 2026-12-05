package com.teamterra.stockbridge.core.data.settings

/** Which server the app talks to. The debug menu switches it. */
enum class EnvironmentId { Local, Azure }

enum class ThemeMode { System, Light, Dark }

data class AppSettings(
    val environment: EnvironmentId,
    val localUrl: String,
    val azureUrl: String,
    /** Demo mode: payments are simulated, and every simulated input carries the Simulated tag. */
    val demoMode: Boolean,
    val theme: ThemeMode,
) {
    val baseUrl: String
        get() = when (environment) {
            EnvironmentId.Local -> localUrl
            EnvironmentId.Azure -> azureUrl.ifBlank { localUrl }
        }

    val azureConfigured: Boolean get() = azureUrl.isNotBlank()
}

/** Per-app defaults from each app's BuildConfig: the delivery app starts in light theme (sunlight). */
interface AppDefaults {
    val theme: ThemeMode
    val localUrl: String
    val azureUrl: String
}
