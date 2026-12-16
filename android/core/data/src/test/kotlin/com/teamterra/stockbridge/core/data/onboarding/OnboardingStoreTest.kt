package com.teamterra.stockbridge.core.data.onboarding

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class OnboardingStoreTest {
    @get:Rule
    val files = TemporaryFolder()

    @Test
    fun thePhonesOwnRecognizerIsTheDefaultAndAStoredSarvamPickIsKept() = runTest {
        val path = files.root.resolve("onboarding.preferences_pb")
        val data = PreferenceDataStoreFactory.create(scope = backgroundScope) { path }
        val store = DataStoreOnboardingStore(data)

        assertEquals(SpeechEngineChoice.Device, store.current().speechEngine)
        data.edit { it[stringPreferencesKey("speech_engine")] = "Sarvam" }
        assertEquals(SpeechEngineChoice.Sarvam, store.current().speechEngine)
        data.edit { it[stringPreferencesKey("speech_engine")] = "something-old" }
        assertEquals(SpeechEngineChoice.Device, store.current().speechEngine)
        store.setSpeechEngine(SpeechEngineChoice.Sarvam)
        assertEquals(SpeechEngineChoice.Sarvam, store.current().speechEngine)
        store.setSpeechEngine(SpeechEngineChoice.Device)
        assertEquals(SpeechEngineChoice.Device, store.current().speechEngine)
    }
}
