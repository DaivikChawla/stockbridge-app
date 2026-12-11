package com.teamterra.stockbridge.feature.counter

import com.teamterra.stockbridge.core.data.consent.ConsentRecord
import com.teamterra.stockbridge.core.data.consent.ConsentState
import com.teamterra.stockbridge.core.data.onboarding.CounterMode
import com.teamterra.stockbridge.core.model.api.ConsentKind
import com.teamterra.stockbridge.feature.counter.speech.ListenStatus
import com.teamterra.stockbridge.feature.counter.speech.StopReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * How Auto ends when something it needs goes away (issue #56, consent). NoConsent and NoPermission start again by
 * themselves, so Manual, a sign-out and another shop must never end as either.
 */
class GateEndTest {
    private val mic = mapOf(ConsentKind.MICROPHONE to ConsentRecord(ConsentKind.MICROPHONE, "c", "2026-12-05T09:00:00Z", null))
    private val live = ConsentState("shop-1", loaded = true, live = mic)

    private fun end(
        shopId: String? = "shop-1",
        consents: ConsentState = live,
        mode: CounterMode = CounterMode.Auto,
        hasMic: Boolean = true,
        paused: Boolean = false
    ) = gateEnd(shopId, consents, mode, hasMic, paused)

    @Test
    fun withEverythingInPlaceItGoesOn() = assertNull(end())

    @Test
    fun manualModeIsTheOwnersOwnStop() {
        assertEquals(ListenStatus.Off, end(mode = CounterMode.Manual))
        // Settings turns the consent off and the mode to Manual: either order ends in a plain stop.
        assertEquals(ListenStatus.Off, end(mode = CounterMode.Manual, consents = live.copy(live = emptyMap())))
    }

    @Test
    fun aSignOutOrAnotherShopNeverLooksLikeAConsentThatMayComeBack() {
        assertEquals(ListenStatus.Stopped(StopReason.SignedOut), end(shopId = null))
        assertEquals(ListenStatus.Stopped(StopReason.SignedOut), end(consents = live.copy(shopId = "shop-2")))
        // Sign-out clears the consents before the session: what is known is gone, not turned off.
        assertEquals(ListenStatus.Stopped(StopReason.ConsentUnverified), end(consents = ConsentState()))
    }

    @Test
    fun theOwnersPauseNeverTurnsIntoListening() {
        assertNull(end(paused = true))
        assertEquals(ListenStatus.Off, end(paused = true, consents = live.copy(live = emptyMap())))
        assertEquals(ListenStatus.Off, end(paused = true, hasMic = false))
    }

    @Test
    fun onlyTheOwnersConsentAndAndroidsPermissionMayReopen() {
        assertEquals(ListenStatus.Stopped(StopReason.NoConsent), end(consents = live.copy(live = emptyMap())))
        assertEquals(
            ListenStatus.Stopped(StopReason.NoConsent),
            end(consents = live.copy(withdrawing = setOf(ConsentKind.MICROPHONE)))
        )
        assertEquals(ListenStatus.Stopped(StopReason.NoPermission), end(hasMic = false))
    }
}
