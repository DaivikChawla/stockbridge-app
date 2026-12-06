package com.teamterra.stockbridge.feature.books

import com.teamterra.stockbridge.core.network.http.ApiError
import com.teamterra.stockbridge.feature.books.khata.Direction
import com.teamterra.stockbridge.feature.books.khata.KhataMath
import com.teamterra.stockbridge.feature.books.khata.LedgerLine
import com.teamterra.stockbridge.feature.books.khata.Voice
import com.teamterra.stockbridge.feature.books.khata.voiceOf
import com.teamterra.stockbridge.feature.counter.speech.StopReason
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KhataMathTest {
    private val book = Samples.book

    @Test
    fun customersOweMostFirstWithTheirSince() {
        val c = KhataMath.customers(book)
        assertEquals(listOf("Lakshmi akka", "Sharma ji", "Pinky", "Ramesh"), c.map { it.label })
        assertEquals(45000L, c.first().duePaise)
        assertEquals(Instant.parse("2026-11-28T08:00:00Z"), c.first().since)
        assertEquals(c.sumOf { it.duePaise }, book.totalDuePaise.toLong())
    }

    @Test
    fun settleOpensWithTheFullDue() {
        assertEquals(7000L, KhataMath.settlePrefill(KhataMath.dueOf(book, "Sharma ji")))
        assertEquals(0L, KhataMath.settlePrefill(-1000))
        assertEquals(0L, KhataMath.dueOf(book, "Nobody"))
    }

    @Test
    fun ledgerMarksPaymentsBillsAndVoice() {
        val sharma = KhataMath.ledger(book.entries, "Sharma ji")
        assertEquals(listOf("e5", "e4"), sharma.map { it.id })
        assertTrue(sharma[0].isPayment)
        assertTrue(sharma[1].byVoice)
        val ramesh = KhataMath.ledger(book.entries, "Ramesh").single()
        assertTrue(ramesh.fromBill)
        assertFalse(ramesh.isPayment)
    }

    @Test
    fun signsAndTypedAmounts() {
        assertEquals(12000L, KhataMath.signed(12000, Direction.Udhar))
        assertEquals(-5000L, KhataMath.signed(5000, Direction.Paid))
        assertNull(KhataMath.signed(0, Direction.Udhar))
        assertEquals(12000L, KhataMath.typedPaise("120"))
        assertNull(KhataMath.typedPaise(""))
        assertNull(KhataMath.typedPaise("12a"))
        assertNull(KhataMath.typedPaise("1234567"))
        // Paise can be typed, so a balance like ₹28.50 can be settled in full; ₹0 never saves.
        assertEquals(2850L, KhataMath.typedPaise("28.50"))
        assertEquals(2850L, KhataMath.typedPaise("28.5"))
        assertEquals(2800L, KhataMath.typedPaise("28."))
        assertNull(KhataMath.typedPaise("0"))
        assertNull(KhataMath.typedPaise("28.505"))
        assertEquals("28.50", KhataMath.typedOf(2850L))
        assertEquals("120", KhataMath.typedOf(12000L))
    }

    @Test
    fun refusedReadBacksInWords() {
        assertEquals(Voice.Offline, voiceOf(ApiError.Offline))
        assertEquals(Voice.NotUnderstood, voiceOf(http(422, "not_understood")))
        assertEquals(Voice.Blocked(StopReason.NoConsent), voiceOf(http(403, "consent_missing")))
        assertEquals(Voice.Failed, voiceOf(http(500, "server_error")))
    }

    @Test
    fun namesForTheChips() {
        assertEquals("Lakshmi akka", KhataMath.names(book).first())
        assertEquals(4, KhataMath.names(book).size)
    }

    @Test
    fun aBillEditedDownIsACorrectionNotAPayment() {
        val at = Instant.parse("2026-12-07T10:00:00Z")
        val correction = LedgerLine("a", at, -2000, fromBill = true, byVoice = false)
        val paid = LedgerLine("b", at, -2000, fromBill = false, byVoice = false)
        assertTrue(correction.isBillCorrection)
        assertFalse(correction.isPayment)
        assertTrue(paid.isPayment)
        assertFalse(paid.isBillCorrection)
    }
}
