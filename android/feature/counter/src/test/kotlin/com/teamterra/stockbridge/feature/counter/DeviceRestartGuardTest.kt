package com.teamterra.stockbridge.feature.counter

import com.teamterra.stockbridge.core.testing.testSession
import com.teamterra.stockbridge.feature.counter.data.AlertTicket
import com.teamterra.stockbridge.feature.counter.speech.GuardedStart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Task 24 (parent's review): the device recognizer never restarts for a login or a consent it no longer has. */
class DeviceRestartGuardTest {
    private val first = testSession("https://api.test").copy(sessionId = "login-1")
    private val ticket = requireNotNull(AlertTicket.of(first))

    @Test
    fun aRestartAfterALoginChangeOrAWithdrawalNeverCallsStartListening() {
        var signedIn = first
        var consentOn = true
        var gateOpen = true
        var starts = 0
        var refusals = 0
        val guard = GuardedStart({ micStillAuthorised(signedIn, ticket, gateOpen, consentOn) }, { starts++ }, { refusals++ })

        guard.run() // the first start, authorised
        assertEquals(1, starts)

        signedIn = first.copy(sessionId = "login-2") // the same owner signed in again
        guard.run() // a restart after results
        assertEquals("no start for another login", 1, starts)

        signedIn = first
        consentOn = false // a withdrawal
        guard.run()
        assertEquals(1, starts)

        consentOn = true
        gateOpen = false // the 30 s re-check closed the gate, or Pause
        guard.run()
        assertEquals(1, starts)
        assertEquals(3, refusals)
    }

    @Test
    fun onlyTheAuthorisedLoginWithTheGateOpenMayListen() {
        assertTrue(micStillAuthorised(first, ticket, gateOpen = true, consentOn = true))
        assertFalse(micStillAuthorised(null, ticket, gateOpen = true, consentOn = true))
        assertFalse(micStillAuthorised(first.copy(userId = "user-2"), ticket, gateOpen = true, consentOn = true))
    }
}
