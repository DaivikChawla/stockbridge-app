package com.teamterra.stockbridge.feature.onboarding

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.teamterra.stockbridge.core.data.consent.ConsentRecord
import com.teamterra.stockbridge.core.data.consent.ConsentState
import com.teamterra.stockbridge.core.data.onboarding.CounterMode
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.model.api.ConsentKind
import com.teamterra.stockbridge.core.ui.SilentSpeaker
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Consent gating (prompt 19): the phone never asks Android for the microphone, and never opens notification access,
 * before the owner's Yes is saved on the server. Settings never starts the counter in Auto without microphone consent.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ConsentGatingTest {
    @get:Rule val compose = createComposeRule()

    private class Recorder : ConsentEffects {
        var mic = 0
        var alerts = 0

        override fun requestMicrophone() {
            mic++
        }

        override fun openPaymentAlertSettings() {
            alerts++
        }
    }

    private fun string(id: Int) = ApplicationProvider.getApplicationContext<android.content.Context>().getString(id)

    private fun consentPage(kind: ConsentKind, recorder: Recorder, onYes: () -> Unit): (ConsentPhase) -> Unit {
        var phase by mutableStateOf<ConsentPhase>(ConsentPhase.Asking)
        compose.setContent {
            StockbridgeTheme {
                CompositionLocalProvider(LocalConsentEffects provides recorder) {
                    ConsentScreen(Step.Consent(kind, 1, 3, assisted = false, phase = phase), "Nandi Distributors", onYes, {
                    }, {}, SilentSpeaker, "en")
                }
            }
        }
        return { phase = it }
    }

    @Test
    fun microphoneIsAskedOnlyAfterTheGrantIsSaved() {
        val recorder = Recorder()
        var yesTaps = 0
        val setPhase = consentPage(ConsentKind.MICROPHONE, recorder) { yesTaps++ }
        compose.waitForIdle()
        assertEquals(0, recorder.mic)

        compose.onNodeWithText(string(R.string.ob_mic_yes)).performClick()
        compose.waitForIdle()
        // Tapping Yes only asks the server; Android is not asked yet.
        assertEquals(1, yesTaps)
        assertEquals(0, recorder.mic)

        setPhase(ConsentPhase.Saving)
        compose.waitForIdle()
        assertEquals(0, recorder.mic)

        setPhase(ConsentPhase.Granted)
        compose.waitForIdle()
        assertEquals(1, recorder.mic)
        assertEquals(0, recorder.alerts)
    }

    @Test
    fun aFailedGrantNeverReachesAndroid() {
        val recorder = Recorder()
        val setPhase = consentPage(ConsentKind.NOTIFICATION_ACCESS, recorder) {}
        setPhase(ConsentPhase.Failed(com.teamterra.stockbridge.core.network.http.ApiError.Offline))
        compose.waitForIdle()
        assertEquals(0, recorder.alerts)
        assertEquals(0, recorder.mic)
    }

    @Test
    fun notificationAccessOpensOnceAfterTheGrant() {
        val recorder = Recorder()
        val setPhase = consentPage(ConsentKind.NOTIFICATION_ACCESS, recorder) {}
        compose.onNodeWithText(string(R.string.ob_alerts_yes)).performClick()
        compose.waitForIdle()
        assertEquals(0, recorder.alerts)
        setPhase(ConsentPhase.Granted)
        compose.waitForIdle()
        assertEquals(1, recorder.alerts)
        assertEquals(0, recorder.mic)
    }

    @Test
    fun settingsStayManualWithoutMicrophoneConsent() {
        var chosen: CounterMode? = null
        compose.setContent {
            StockbridgeTheme {
                androidx.compose.foundation.layout.Column {
                    ShopSettingsContent(
                        ShopSettingsUi(consents = ConsentState("s", loaded = true), counterMode = CounterMode.Auto),
                        onMode = { chosen = it },
                        onTurnOff = {},
                        onTurnOn = {},
                        signOutForHelper = {},
                        signOut = {},
                        onOpenAbout = {}
                    )
                }
            }
        }
        // Saved as Auto, but without consent the counter shows (and starts in) Manual, with the reason.
        compose.onNodeWithText(string(R.string.ob_set_manual)).assertIsSelected()
        compose.onNodeWithTag("auto-needs-mic").assertExists()
        assertEquals(null, chosen)
    }

    @Test
    fun settingsAllowAutoWithMicrophoneConsent() {
        val mic = ConsentRecord(ConsentKind.MICROPHONE, "c", "2026-12-05T10:00:00Z", null)
        compose.setContent {
            StockbridgeTheme {
                androidx.compose.foundation.layout.Column {
                    ShopSettingsContent(
                        ShopSettingsUi(
                            consents = ConsentState("s", loaded = true, live = mapOf(ConsentKind.MICROPHONE to mic)),
                            counterMode = CounterMode.Auto
                        ),
                        {},
                        {},
                        {},
                        {},
                        {},
                        {}
                    )
                }
            }
        }
        compose.onNodeWithText(string(R.string.ob_set_auto)).assertIsSelected()
        compose.onNodeWithTag("auto-needs-mic").assertDoesNotExist()
    }

    @Test
    fun aWithdrawalPendingShowsTryAgain() {
        var retries = 0
        compose.setContent {
            StockbridgeTheme {
                ConsentRow(ConsentKind.MICROPHONE, record = null, canChange = true, onTurnOff = {
                    retries++
                }, onTurnOn = {}, withdrawing = true)
            }
        }
        compose.onNodeWithText(string(R.string.ob_status_withdrawing)).assertExists()
        compose.onNodeWithText(string(R.string.ob_try_again)).performClick()
        assertEquals(1, retries)
    }

    @Test
    fun signInShowsNoErrorBeforeTheOwnerSubmits() {
        // A stale error from before the hand-off must not greet the owner.
        compose.setContent { StockbridgeTheme { SignInScreen(SignInUi(error = SignInError.Phone, ownerNext = true), {}, {}, {}) } }
        compose.onNodeWithText(string(R.string.ob_err_phone)).assertDoesNotExist()
        compose.onNodeWithText(string(R.string.ob_signin_send)).performClick()
        compose.onNodeWithText(string(R.string.ob_err_phone)).assertExists()
    }
}
