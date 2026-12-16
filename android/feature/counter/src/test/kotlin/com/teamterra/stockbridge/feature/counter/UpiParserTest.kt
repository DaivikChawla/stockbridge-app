package com.teamterra.stockbridge.feature.counter

import com.teamterra.stockbridge.feature.counter.upi.UpiAlert
import com.teamterra.stockbridge.feature.counter.upi.UpiApp
import com.teamterra.stockbridge.feature.counter.upi.UpiParser
import com.teamterra.stockbridge.feature.counter.upi.notificationHash
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpiParserTest {
    @Serializable
    data class Expect(val amountPaise: Long, val app: String, val ref: String? = null)

    @Serializable
    data class Case(
        val id: String,
        val source: String,
        val `package`: String,
        val title: String? = null,
        val titleBig: String? = null,
        val text: String? = null,
        val bigText: String? = null,
        val groupSummary: Boolean = false,
        val expect: Expect? = null
    )

    @Serializable
    data class Fixtures(val about: String, val cases: List<Case>)

    private val fixtures: Fixtures =
        Json.decodeFromString(
            Fixtures.serializer(),
            requireNotNull(javaClass.classLoader?.getResource("upi_fixtures.json")).readText()
        )

    private fun Case.alert() = UpiAlert(`package`, title, titleBig, text, bigText, groupSummary)

    @Test
    fun everyFixtureReadsAsExpected() {
        assertTrue(fixtures.cases.size >= 20)
        for (case in fixtures.cases) {
            assertTrue("${case.id}: unknown source", case.source in setOf("s24-capture-redacted", "synthetic"))
            val got = UpiParser.parse(case.alert())
            val want = case.expect
            if (want == null) {
                assertNull("${case.id} must not read as a credit", got)
            } else {
                requireNotNull(got) { "${case.id} should read as a credit" }
                assertEquals(case.id, want.amountPaise, got.amountPaise)
                assertEquals(case.id, want.app, got.app.wire)
                if (want.ref != null) assertEquals(case.id, want.ref, got.ref)
            }
        }
    }

    @Test
    fun onlyTheShapeSeenOnTheS24IsVerified() {
        for (case in fixtures.cases) {
            val got = UpiParser.parse(case.alert()) ?: continue
            assertEquals(case.id, case.source == "s24-capture-redacted", got.verified)
        }
    }

    @Test
    fun thePayersNameNeverComesBack() {
        val got = requireNotNull(UpiParser.parse(UpiAlert(GPAY, "Meena Rao paid you ₹313.00", text = "Sent using Paytm UPI")))
        assertFalse(got.toString().contains("Meena"))
        assertFalse(got.toString().contains("Rao"))
    }

    @Test
    fun aBalanceWordEndsTheCreditClauseInsteadOfDroppingIt() {
        val got = UpiParser.parse(UpiAlert("com.phonepe.app", "₹75 received, details available", text = "Tap to view"))
        assertEquals(7500L, got?.amountPaise)
        // Everything from the balance word on is still ignored, and so is an amount right before it.
        assertNull(UpiParser.parse(UpiAlert("net.one97.paytm", "Paytm", text = "Payment received, ₹1,240 available balance")))
        assertNull(UpiParser.parse(UpiAlert("com.phonepe.app", "Balance ₹1,240.50 | ₹75 received", text = "UPI")))
        assertEquals(
            24000L,
            UpiParser.parse(
                UpiAlert("net.one97.paytm", "Paytm", text = "Payment received: 240 INR. Available balance: ₹1,240")
            )?.amountPaise
        )
    }

    @Test
    fun theCapturedGooglePayShapeStillReadsAndItsEmptySummaryIsIgnored() {
        val got = requireNotNull(UpiParser.parse(UpiAlert(GPAY, "Meena Rao paid you ₹1.00", text = "Sent using Paytm UPI")))
        assertEquals(100L, got.amountPaise)
        assertEquals(UpiApp.GooglePay, got.app)
        assertTrue(got.verified)
        assertFalse(got.toString().contains("Meena"))
        assertNull(UpiParser.parse(UpiAlert(GPAY, isGroupSummary = true)))
        assertNull(UpiParser.parse(UpiAlert(GPAY)))
    }

    @Test
    fun anAlertNeverPrintsItsText() {
        val alert = UpiAlert(GPAY, "Meena Rao paid you ₹313.00", text = "Sent using Paytm UPI")
        assertFalse(alert.toString().contains("Meena"))
    }

    @Test
    fun narrowAndPlainNoBreakSpacesAreRead() {
        val got = UpiParser.parse(UpiAlert(GPAY, "Meena\u00A0Rao paid you\u202F₹45.00", text = "Sent using Paytm UPI"))
        assertEquals(4500L, got?.amountPaise)
    }

    @Test
    fun theShellPackageIsReadOnlyOnADebugBuildAndIsSimulated() {
        val alert = UpiAlert(UpiParser.SHELL_PACKAGE, "Meena Rao paid you ₹313.00", text = "Sent using Paytm UPI")
        assertNull(UpiParser.parse(alert, allowShell = false))
        val got = requireNotNull(UpiParser.parse(alert, allowShell = true))
        assertEquals(UpiApp.Simulated, got.app)
        assertEquals(31300L, got.amountPaise)
        assertFalse(UpiParser.watches(UpiParser.SHELL_PACKAGE, allowShell = false))
        assertTrue(UpiParser.watches(GPAY, allowShell = false))
        assertFalse(UpiParser.watches("com.whatsapp", allowShell = true))
    }

    @Test
    fun theSameNotificationGivesTheSameHashAndAnotherPaymentAnotherOne() {
        val a = notificationHash(UpiApp.GooglePay, 31300, "0|com.google…|7|null|10123", 1_733_400_000_000)
        assertEquals(a, notificationHash(UpiApp.GooglePay, 31300, "0|com.google…|7|null|10123", 1_733_400_000_000))
        assertNotEquals(a, notificationHash(UpiApp.GooglePay, 31300, "0|com.google…|7|null|10123", 1_733_400_009_000))
        assertTrue(Regex("^[A-Za-z0-9_-]{16,128}$").matches(a))
    }

    @Test
    fun paiseAreReadWithTheLakhCap() {
        assertEquals(100L, UpiParser.paise("1.00"))
        assertEquals(125050L, UpiParser.paise("1,250.50"))
        assertEquals(50L, UpiParser.paise("0.5"))
        assertNull(UpiParser.paise("0.00"))
        assertEquals(10_000_000L, UpiParser.paise("1,00,000"))
        assertNull(UpiParser.paise("1,00,000.01"))
    }

    @Test
    fun paidToYouReadsAsCreditWhilePaidToSomeoneElseIsRejected() {
        val credit = requireNotNull(UpiParser.parse(UpiAlert(GPAY, "Meena", text = "₹50.00 • Paid to you")))
        assertEquals(5000L, credit.amountPaise)
        assertEquals(UpiApp.GooglePay, credit.app)
        assertNull(UpiParser.parse(UpiAlert(GPAY, "Meena", text = "₹50.00 • Paid to Meena")))
    }

    private companion object {
        const val GPAY = "com.google.android.apps.nbu.paisa.user"
    }
}
