package com.teamterra.stockbridge.core.data.onboarding

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.teamterra.stockbridge.core.model.api.ConsentKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** How the counter starts: listening (Auto) or by hand (Manual). Auto needs the owner's microphone consent. */
enum class CounterMode { Auto, Manual }

/**
 * Which engine hears the counter in Auto mode: the phone's own recognizer (the default) or Sarvam, which the owner
 * can pick in Settings. Only that pick is stored, so a phone where nobody picked starts on the phone's own.
 */
enum class SpeechEngineChoice { Device, Sarvam }

data class OnboardingPrefs(
    val languageChosen: Boolean = false,
    /** "user:shop:kind" the owner said No to, so the pages don't ask again. Settings can still turn them on. */
    val declined: Set<String> = emptySet(),
    /** "user:shop" where the owner checked what a helper recorded for them. */
    val reviewed: Set<String> = emptySet(),
    val counterMode: CounterMode = CounterMode.Manual,
    val speechEngine: SpeechEngineChoice = SpeechEngineChoice.Device
) {
    fun declined(userId: String, shopId: String, kind: ConsentKind) = key(userId, shopId, kind) in declined

    fun reviewed(userId: String, shopId: String) = "$userId:$shopId" in reviewed
}

/**
 * What this phone remembers about onboarding. It never decides consent: the server does (see ConsentRepository).
 * It only stops the pages from asking again for something the owner already declined.
 */
interface OnboardingStore {
    val prefs: Flow<OnboardingPrefs>

    suspend fun current(): OnboardingPrefs = prefs.first()

    suspend fun setLanguageChosen()

    suspend fun setDeclined(userId: String, shopId: String, kind: ConsentKind, declined: Boolean)

    suspend fun setReviewed(userId: String, shopId: String)

    suspend fun setCounterMode(mode: CounterMode)

    suspend fun setSpeechEngine(engine: SpeechEngineChoice)
}

class DataStoreOnboardingStore(private val dataStore: DataStore<Preferences>) : OnboardingStore {
    override val prefs: Flow<OnboardingPrefs> = dataStore.data.map { p ->
        OnboardingPrefs(
            languageChosen = p[LANGUAGE_CHOSEN] ?: false,
            declined = p[DECLINED].orEmpty(),
            reviewed = p[REVIEWED].orEmpty(),
            counterMode = p[COUNTER_MODE]?.let { runCatching { CounterMode.valueOf(it) }.getOrNull() } ?: CounterMode.Manual,
            speechEngine = SpeechEngineChoice.entries.firstOrNull { it.name.equals(p[SPEECH_ENGINE], ignoreCase = true) }
                ?: SpeechEngineChoice.Device
        )
    }

    override suspend fun setLanguageChosen() {
        dataStore.edit { it[LANGUAGE_CHOSEN] = true }
    }

    override suspend fun setDeclined(userId: String, shopId: String, kind: ConsentKind, declined: Boolean) {
        dataStore.edit {
            val k = key(userId, shopId, kind)
            val now = it[DECLINED].orEmpty()
            it[DECLINED] = if (declined) now + k else now - k
        }
    }

    override suspend fun setReviewed(userId: String, shopId: String) {
        dataStore.edit { it[REVIEWED] = it[REVIEWED].orEmpty() + "$userId:$shopId" }
    }

    override suspend fun setCounterMode(mode: CounterMode) {
        dataStore.edit { it[COUNTER_MODE] = mode.name }
    }

    override suspend fun setSpeechEngine(engine: SpeechEngineChoice) {
        dataStore.edit { it[SPEECH_ENGINE] = engine.name }
    }

    private companion object {
        val LANGUAGE_CHOSEN = booleanPreferencesKey("language_chosen")
        val DECLINED = stringSetPreferencesKey("declined")
        val REVIEWED = stringSetPreferencesKey("reviewed")
        val COUNTER_MODE = stringPreferencesKey("counter_mode")
        val SPEECH_ENGINE = stringPreferencesKey("speech_engine")
    }
}

private fun key(userId: String, shopId: String, kind: ConsentKind) = "$userId:$shopId:${kind.name}"
