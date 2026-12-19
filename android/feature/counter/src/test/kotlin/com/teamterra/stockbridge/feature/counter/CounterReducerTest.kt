package com.teamterra.stockbridge.feature.counter

import com.teamterra.stockbridge.core.model.api.CounterLineOut
import com.teamterra.stockbridge.core.model.api.CounterOut
import com.teamterra.stockbridge.feature.counter.Samples.counter
import com.teamterra.stockbridge.feature.counter.Samples.heard
import com.teamterra.stockbridge.feature.counter.Samples.payment
import com.teamterra.stockbridge.feature.counter.Samples.sale
import com.teamterra.stockbridge.feature.counter.Samples.view
import com.teamterra.stockbridge.feature.counter.data.AlertTicket
import com.teamterra.stockbridge.feature.counter.data.Chosen
import com.teamterra.stockbridge.feature.counter.data.CounterEvent
import com.teamterra.stockbridge.feature.counter.data.CounterProblem
import com.teamterra.stockbridge.feature.counter.data.CounterRules
import com.teamterra.stockbridge.feature.counter.data.CounterState
import com.teamterra.stockbridge.feature.counter.data.HeardWords
import com.teamterra.stockbridge.feature.counter.data.ManualPayment
import com.teamterra.stockbridge.feature.counter.data.Outcome
import com.teamterra.stockbridge.feature.counter.data.QueuedSale
import com.teamterra.stockbridge.feature.counter.data.UnverifiedPayment
import com.teamterra.stockbridge.feature.counter.data.reduce
import com.teamterra.stockbridge.feature.counter.upi.UpiApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The phone's side of session-to-payment matching: what the counter shows after each event. */
class CounterReducerTest {
    private fun fold(vararg events: CounterEvent) = events.fold(CounterState(shopId = Samples.SHOP), ::reduce)

    private fun words(text: String, id: String, at: Long = 0) = CounterEvent.WordsHeard(HeardWords(text, at, id))

    @Test
    fun wordsThenAMatchingPaymentShowTheSavedBill() {
        val s =
            fold(
                words("one Bournvita", "u1"),
                CounterEvent.HeardApplied("u1", heard(counter("bournvita_500"))),
                CounterEvent.PaymentPosted(view(), payment("saved", sale("saved", lines = Samples.savedLines)))
            )
        assertTrue(s.outcome is Outcome.Saved)
        assertTrue(s.words.single().sent)
        assertEquals("pay-1", s.payment?.paymentId)
    }

    @Test
    fun aPaymentFirstWaitsForWordsAndTheWordsCloseIt() {
        var s = fold(CounterEvent.PaymentPosted(view(), payment("waiting")))
        assertTrue(s.outcome is Outcome.WaitingForWords)
        s = reduce(s, words("one Bournvita", "u1"))
        assertTrue("the paid customer's words don't start a new one", s.payment != null)
        s = reduce(s, CounterEvent.HeardApplied("u1", heard(counter(), sale("saved", lines = Samples.savedLines))))
        assertTrue(s.outcome is Outcome.Saved)
    }

    @Test
    fun aPaymentWithNoWordsWhenItsOwnDeadlineExpiresOffersManual() {
        val v = view()
        var s = fold(CounterEvent.PaymentPosted(v, payment("waiting")))
        s = reduce(s, CounterEvent.WaitExpired("another-hash-000000", "pay-1"))
        assertTrue(s.outcome is Outcome.WaitingForWords)
        s = reduce(s, CounterEvent.WaitExpired(v.hash, null))
        assertTrue(s.outcome is Outcome.WaitingForWords)
        s = reduce(s, CounterEvent.WaitExpired(v.hash, "pay-1"))
        assertTrue(s.outcome is Outcome.NothingHeard)
    }

    @Test
    fun twoBasketsAskAndTheAnswerSavesOnlyWhenTheServerSaysSo() {
        var s = fold(CounterEvent.PaymentPosted(view(), payment("needs_answer", sale("needs_answer", Samples.packQuestion))))
        val ask = s.outcome as Outcome.Ask
        assertEquals(2, ask.question.options.size)
        s = reduce(s, CounterEvent.Chose(Chosen("sale-1", 2, "goodday_20", null, 5)))
        assertTrue("a tap alone is not a saved bill", s.outcome is Outcome.Ask)
        s = reduce(s, CounterEvent.SaleChanged(sale("saved", lines = Samples.savedLines)))
        assertTrue(s.outcome is Outcome.Saved)
        assertNull(s.chosen)
    }

    @Test
    fun anAnswerThatBringsAnotherQuestionStaysAQuestion() {
        var s = fold(CounterEvent.PaymentPosted(view(), payment("needs_answer", sale("needs_answer", Samples.packQuestion))))
        s = reduce(s, CounterEvent.SaleChanged(sale("needs_answer", Samples.packQuestion)))
        assertTrue(s.outcome is Outcome.Ask)
        s = reduce(s, CounterEvent.SaleChanged(sale("flagged")))
        assertTrue(s.outcome is Outcome.Mismatch)
    }

    @Test
    fun anUpdateForAnotherSaleIsIgnored() {
        val s =
            fold(
                CounterEvent.PaymentPosted(view(), payment("needs_answer", sale("needs_answer", Samples.packQuestion))),
                CounterEvent.SaleChanged(sale("saved", id = "someone-else"))
            )
        assertTrue(s.outcome is Outcome.Ask)
    }

    @Test
    fun wordsAfterASavedBillStartTheNextCustomer() {
        val s =
            fold(
                words("one Bournvita", "u1"),
                CounterEvent.PaymentPosted(view(), payment("saved", sale("saved", lines = Samples.savedLines))),
                words("two Parle-G", "u2")
            )
        assertEquals(listOf("u2"), s.words.map { it.utteranceId })
        assertNull(s.payment)
        assertTrue(s.outcome is Outcome.Listening)
    }

    @Test
    fun theSameNotificationPostedTwiceKeepsOneBill() {
        val v = view()
        val saved = payment("saved", sale("saved", lines = Samples.savedLines))
        val s = fold(CounterEvent.PaymentPosted(v, saved), CounterEvent.PaymentPosted(v, saved))
        assertTrue(s.outcome is Outcome.Saved)
        assertEquals(v.hash, s.payment?.hash)
    }

    @Test
    fun anIgnoredAlertChangesNothing() {
        val before = fold(words("one Bournvita", "u1"))
        assertEquals(before, reduce(before, CounterEvent.PaymentPosted(view(), payment("ignored"))))
    }

    @Test
    fun offlineAPaymentHeldThenQueuedSaysWillSend() {
        val s =
            fold(
                words("one Bournvita", "u1"),
                CounterEvent.Delivered(setOf("u1"), com.teamterra.stockbridge.feature.counter.data.Delivery.NotDelivered),
                CounterEvent.PaymentHeld(view()),
                CounterEvent.SaleQueued(QueuedSale(31300, "one Bournvita", cash = false))
            )
        assertTrue(s.outcome is Outcome.Queued)
        assertEquals(1, s.unsentWords(now = 10).size)
        assertEquals(0, s.unsentWords(now = CounterRules.POOL_MS + 1).size)
    }

    @Test
    fun anUnverifiedAppAsksFirst() {
        var s = fold(CounterEvent.UnverifiedArrived(UnverifiedPayment(24000, UpiApp.PhonePe, 0, "h")))
        assertTrue(s.outcome is Outcome.ConfirmPayment)
        s = reduce(s, CounterEvent.UnverifiedAnswered("h"))
        assertTrue(s.outcome is Outcome.Idle)
    }

    private fun asked(hash: String, paise: Long = 24000, at: Long = 0) =
        CounterEvent.UnverifiedArrived(UnverifiedPayment(paise, UpiApp.PhonePe, at, hash))

    /** Issue #56 (money): the next customer's payment used to wipe an alert the owner had not answered. */
    @Test
    fun anUnansweredAlertSurvivesTheNextPayment() {
        val before = fold(asked("phonepe-a"))
        val online = reduce(before, CounterEvent.PaymentPosted(view(), payment("saved", sale("saved", lines = Samples.savedLines))))
        val offline = reduce(before, CounterEvent.PaymentHeld(view()))
        listOf(online, offline).forEach { s ->
            assertEquals("phonepe-a", (s.outcome as Outcome.ConfirmPayment).payment.hash)
            assertEquals(view().hash, s.payment?.hash)
        }
        // Answered: the bill that was made meanwhile is there.
        assertTrue(reduce(online, CounterEvent.UnverifiedAnswered("phonepe-a")).outcome is Outcome.Saved)
    }

    @Test
    fun anAlertOvertakenByAnotherPaymentIsLate() {
        // Its Yes goes to Manual: posted now, the server would match it with the words of the customer who paid since.
        val s = reduce(fold(asked("phonepe-a")), CounterEvent.PaymentPosted(view(), payment("waiting")))
        assertTrue(s.unverified!!.late)
        // An answer still on its way for a payment made before this alert doesn't overtake it.
        val earlier = reduce(fold(asked("phonepe-b", at = 2_000_000)), CounterEvent.PaymentPosted(view(), payment("waiting")))
        assertFalse(earlier.unverified!!.late)
    }

    @Test
    fun twoAlertsInARowBothKeepTheFastPath() {
        // Yes to the first posts it; the second came after that payment, so it is not overtaken.
        var s = fold(asked("a", at = 1_000), asked("b", at = 5_000))
        s = reduce(s, CounterEvent.UnverifiedAnswered("a"))
        s = reduce(s, CounterEvent.PaymentPosted(view(hash = "a", at = 1_000), payment("waiting")))
        assertFalse(s.unverified!!.late)
    }

    @Test
    fun anAlertIsLateOnceWordsCameTooLateToBeItsOwn() {
        val inTime = fold(asked("a", at = 0), words("one Bournvita", "u1", at = CounterRules.WORDS_AFTER_PAYMENT_MS))
        assertFalse(inTime.unverified!!.late)
        val after = reduce(inTime, words("two Parle-G", "u2", at = CounterRules.WORDS_AFTER_PAYMENT_MS + 1))
        assertTrue(after.unverified!!.late)
        // Asked again after the server didn't answer: still late, not fast again.
        val back = reduce(after, CounterEvent.UnverifiedReturned(UnverifiedPayment(24000, UpiApp.PhonePe, 0, "a")))
        assertTrue(back.unverified!!.late)
    }

    /** Offline, the next payment stayed under the bill waiting to send, and that customer's words then erased it. */
    @Test
    fun offlineTheNextPaymentStartsTheNextCustomer() {
        val queued = fold(CounterEvent.PaymentHeld(view("a")), CounterEvent.SaleQueued(QueuedSale(31300, "one Bournvita", false, "t")))
        var s = reduce(queued, CounterEvent.PaymentHeld(view("b")))
        assertNull(s.queued)
        s = reduce(s, words("two Parle-G", "u2"))
        assertEquals("b", s.payment?.hash)
        assertEquals(listOf("u2"), s.words.map { it.utteranceId })
    }

    @Test
    fun alertsAreAskedOneAtATimeOldestFirstAndOnlyAnAnswerRemovesOne() {
        var s = fold(asked("a"), asked("b"), asked("a"))
        assertEquals(listOf("a", "b"), s.toConfirm.map { it.hash })
        s = reduce(s, CounterEvent.NextCustomer)
        s = reduce(s, words("two Parle-G", "u9"))
        assertEquals("a", s.unverified?.hash)
        s = reduce(s, CounterEvent.UnverifiedAnswered("a"))
        assertEquals("b", s.unverified?.hash)
        s = reduce(s, CounterEvent.UnverifiedAnswered("b"))
        assertTrue(s.outcome is Outcome.Listening)
    }

    @Test
    fun anOpenQuestionDoesNotKeepTheLastBillUnderTheNextCustomersWords() {
        val s =
            fold(
                CounterEvent.PaymentPosted(view(), payment("saved", sale("saved", lines = Samples.savedLines))),
                asked("a"),
                words("two Parle-G", "u2")
            )
        assertNull(s.sale)
        assertEquals(listOf("u2"), s.words.map { it.utteranceId })
        assertEquals("a", s.unverified?.hash)
    }

    @Test
    fun aNewLoginNeverSeesTheOldLoginsAlerts() {
        val s = reduce(fold(asked("a"), asked("b")), CounterEvent.ShopChanged("shop-1", "login-2"))
        assertTrue(s.toConfirm.isEmpty())
    }

    private val ticket = AlertTicket("owner-1", "shop-1", "https://api.test")

    private fun late(hash: String) = CounterEvent.HandedToManual(ManualPayment.Late(24000, UpiApp.PhonePe, hash, 0, ticket))

    /** #80 review: a payment waiting for Manual is its own card. It never hides the next bill or question. */
    @Test
    fun aWaitingHandOffNeverHidesTheNextBill() {
        val flagged = fold(late("a"), CounterEvent.PaymentPosted(view(), payment("flagged", sale("flagged"))))
        assertTrue(flagged.outcome is Outcome.Mismatch)
        assertEquals("a", flagged.handoff?.hash)
        val question = sale("needs_answer", question = Samples.packQuestion)
        assertTrue(fold(late("a"), CounterEvent.PaymentPosted(view(), payment("needs_answer", question))).outcome is Outcome.Ask)
        assertTrue(fold(late("a"), asked("b")).outcome is Outcome.ConfirmPayment)
        assertTrue(fold(late("a"), words("two Parle-G", "u2")).outcome is Outcome.Listening)
    }

    @Test
    fun aSecondYesWaitsItsTurnOnTheCard() {
        var s = fold(late("a"), late("b"), late("a"))
        assertEquals(listOf("a", "b"), s.handoffs.map { it.hash })
        assertTrue("never bounced back as a question", s.toConfirm.isEmpty())
        s = reduce(s, CounterEvent.HandoffDone("a"))
        assertEquals("b", s.handoff?.hash)
    }

    @Test
    fun theCardLivesUntilManualSavesItOrTheOwnerDropsIt() {
        var s = fold(late("a"))
        // Customers come and go; the payment stays on its card.
        s = reduce(s, CounterEvent.PaymentPosted(view(), payment("saved", sale("saved", lines = Samples.savedLines))))
        s = reduce(s, words("two Parle-G", "u2"))
        s = reduce(s, CounterEvent.NextCustomer)
        assertEquals("a", s.handoff?.hash)
        // A Manual bill took it and was abandoned by the owner's Next: dropped, and the owner is told.
        s = reduce(s, CounterEvent.HandoffClaimed("a", "draft-1"))
        s = reduce(s, CounterEvent.NextCustomer)
        assertNull(s.handoff)
        assertEquals(CounterProblem.LateDropped, s.problem)
        // Another login never sees the last one's.
        assertTrue(reduce(fold(late("c")), CounterEvent.ShopChanged("shop-1", "login-2")).handoffs.isEmpty())
    }

    @Test
    fun aNewShopStartsClean() {
        val s = fold(words("one Bournvita", "u1"), CounterEvent.ShopChanged("shop-2"))
        assertEquals(CounterState(shopId = "shop-2"), s)
    }

    @Test
    fun onlyTheQueuedBillsOwnSaleReplacesWillSend() {
        val queued = fold(CounterEvent.SaleQueued(QueuedSale(31300, "one Bournvita", cash = false, createdAt = "2026-12-05T10:16:00Z")))
        val other =
            reduce(
                queued,
                CounterEvent.QueuedDelivered(sale("saved", id = "other").copy(clientCreatedAt = "2026-12-05T10:20:00.000000+00:00"))
            )
        assertTrue(other.outcome is Outcome.Queued)
        val mine = reduce(queued, CounterEvent.QueuedDelivered(sale("saved").copy(clientCreatedAt = "2026-12-05T10:16:00.000000+00:00")))
        assertTrue(mine.outcome is Outcome.Saved)
    }

    @Test
    fun wordsAreForgottenAfterThePoolWindow() {
        val s = fold(words("one Bournvita", "u1", at = 0), words("two Parle-G", "u2", at = 100_000))
        assertEquals(listOf("u2"), reduce(s, CounterEvent.Prune(CounterRules.POOL_MS + 1)).words.map { it.utteranceId })
    }

    @Test
    fun aLateSimulatedSaleNeverClearsALivePaymentOrItsWords() {
        val live = fold(
            CounterEvent.SimulationRequested("sim-1"),
            words("one Bournvita", "u1"),
            CounterEvent.PaymentPosted(view(), payment("waiting"))
        )
        val after =
            reduce(
                live,
                CounterEvent.SimulatedSale(
                    "sim-1",
                    view(hash = "sim-hash-0000000001").copy(simulated = true),
                    sale("saved", id = "sim-sale")
                )
            )
        assertEquals(live.payment, after.payment)
        assertEquals(live.words, after.words)
        assertNull(after.sale)
    }

    @Test
    fun aSimulatedSaleIsShownOnlyForItsOwnRequestOnAnIdleCounter() {
        val idle = fold(CounterEvent.SimulationRequested("sim-2"))
        assertNull(reduce(idle, CounterEvent.SimulatedSale("sim-1", view(), sale("saved"))).sale)
        assertEquals("sale-1", reduce(idle, CounterEvent.SimulatedSale("sim-2", view(), sale("saved"))).sale?.id)
    }

    /** Task 24 (#63): a counter read that started before a cash close can't bring the claimed lines back. */
    @Test
    fun aStaleCounterReadNeverRestoresClaimedLines() {
        val lines = counter("bournvita_500", "tata_salt_1kg").copy(cashTotalPaise = 27300)
        var s = fold(CounterEvent.CounterLoaded(lines), CounterEvent.BasketClaimed(setOf("line-0", "line-1")))
        assertTrue(s.counter?.lines.orEmpty().isEmpty())
        s = reduce(s, CounterEvent.CounterLoaded(lines)) // the stale read lands after the claim
        assertTrue("no line to close a second time", s.counter?.lines.orEmpty().isEmpty())
        assertNull(s.counter?.cashTotalPaise)
        // Survives a new customer, too.
        s = reduce(s, CounterEvent.NextCustomer)
        s = reduce(s, CounterEvent.CounterLoaded(lines))
        assertTrue(s.counter?.lines.orEmpty().isEmpty())
    }

    /** Task 24 (#63): a failed close releases its claim, so the basket can be closed again. */
    @Test
    fun aFailedCloseReleasesTheBasket() {
        val lines = counter("bournvita_500").copy(cashTotalPaise = 24500)
        var s = fold(CounterEvent.CounterLoaded(lines), CounterEvent.BasketClaimed(setOf("line-0")))
        s = reduce(s, CounterEvent.BasketReleased(setOf("line-0")))
        s = reduce(s, CounterEvent.CounterLoaded(lines))
        assertEquals(listOf("line-0"), s.counter?.lines?.map { it.id })
        assertEquals(24500, s.counter?.cashTotalPaise)
    }

    /** Task 24 (#63): a late Simulated answer never erases a bill still queued on this phone. */
    @Test
    fun aLateSimulatedResultKeepsTheQueuedBill() {
        var s = fold(CounterEvent.SimulationRequested("sim-1"))
        s = reduce(s, CounterEvent.SaleQueued(QueuedSale(31300, "one Bournvita", cash = true, createdAt = "2026-12-05T10:16:00Z")))
        s = reduce(s, CounterEvent.SimulatedSale("sim-1", view(), sale("saved", lines = Samples.savedLines)))
        assertEquals("one Bournvita", s.queued?.words)
        assertNull(s.simulation)
    }

    @Test
    fun clearBillEmptiesHeardWordsAndLinesAndSurvivesStaleCounterReads() {
        var s =
            fold(
                words("one Bournvita", "u1"),
                CounterEvent.Partial("tata"),
                CounterEvent.HeardApplied("u1", heard(counter("bournvita_500").copy(cashTotalPaise = 24500))),
                asked("phonepe-a")
            )
        s = reduce(s, CounterEvent.Cleared(setOf("line-0"), setOf("u1")))
        assertTrue(s.words.isEmpty())
        assertNull(s.partial)
        assertTrue(s.counter?.lines.orEmpty().isEmpty())
        assertNull(s.counter?.cashTotalPaise)
        assertEquals(Outcome.Idle, s.copy(toConfirm = emptyList()).outcome)
        assertEquals(listOf("phonepe-a"), s.toConfirm.map { it.hash })
        // Stale poll returning the cleared line keeps it hidden.
        s = reduce(s, CounterEvent.CounterLoaded(counter("bournvita_500").copy(cashTotalPaise = 24500)))
        assertTrue(s.counter?.lines.orEmpty().isEmpty())
        assertNull(s.counter?.cashTotalPaise)
        // A new line spoken later appears normally.
        val next = CounterOut(
            "cs-1",
            "open",
            listOf(CounterLineOut("line-new", 1, listOf("tata_salt_1kg"), null, "rules", "2026-12-05T10:17:00Z")),
            cashTotalPaise = 2800
        )
        s = reduce(s, CounterEvent.CounterLoaded(next))
        assertEquals(listOf("line-new"), s.counter?.lines?.map { it.id })
        assertEquals(2800, s.counter?.cashTotalPaise)
    }

    @Test
    fun aFailedCashCloseNeverRestoresClearedLines() {
        val open = counter("bournvita_500").copy(cashTotalPaise = 24500)
        var s = fold(
            CounterEvent.CounterLoaded(open),
            CounterEvent.BasketClaimed(setOf("line-0")),
            CounterEvent.Cleared(setOf("line-0"), emptySet())
        )
        s = reduce(s, CounterEvent.BasketReleased(setOf("line-0")))
        s = reduce(s, CounterEvent.CounterLoaded(open))
        assertTrue(s.counter?.lines.orEmpty().isEmpty())
    }

    @Test
    fun secondPaymentArchivesFirstIntoSwipeDeckEvenWhenAsking() {
        val sale1 = sale("needs_answer", Samples.packQuestion, id = "sale-1")
        val sale2 = sale("saved", id = "sale-2", paid = 2800, lines = Samples.savedLines.take(1))
        var s =
            fold(
                CounterEvent.PaymentPosted(view(hash = "hash-1", at = 100L), payment("needs_answer", sale1, id = "pay-1")),
                CounterEvent.PaymentPosted(
                    view(hash = "hash-2", at = 200L).copy(amountPaise = 2800),
                    payment("saved", sale2, id = "pay-2").copy(amountPaise = 2800)
                )
            )
        assertEquals("sale-2", s.sale?.id)
        assertEquals(1, s.deckCards.size)
        assertEquals("sale-1", s.deckCards.single().sale?.id)
        assertTrue(s.deckCards.single().outcome is Outcome.Ask)
        // Updating the earlier bill updates it inside the swipe deck.
        val resolved1 = sale("saved", id = "sale-1", lines = Samples.savedLines)
        s = reduce(s, CounterEvent.SaleChanged(resolved1))
        assertTrue(s.deckCards.single().outcome is Outcome.Saved)
    }

    @Test
    fun counterShowsServerQuantitiesAndDoesNotRestoreRemovedLines() {
        val open = counter("bournvita_500", "tata_salt_1kg").copy(cashTotalPaise = 27300)
        val adjusted = open.copy(lines = listOf(open.lines[0], open.lines[1].copy(qty = 2)), cashTotalPaise = 30100)
        var s = fold(CounterEvent.CounterLoaded(open), CounterEvent.CounterLoaded(adjusted))
        assertEquals(2, s.counter?.lines?.first { it.id == "line-1" }?.qty)
        assertEquals(30100, s.counter?.cashTotalPaise)
        s = reduce(s, CounterEvent.LinesCleared(setOf("line-1")))
        s = reduce(s, CounterEvent.CounterLoaded(adjusted))
        assertEquals(listOf("line-0"), s.counter?.lines?.map { it.id })
        assertNull(s.counter?.cashTotalPaise)
    }

    @Test
    fun clearSessionWipesActiveBillSwipeDeckAndWordsWhileKeepingAlertsAndHandoffs() {
        val sale1 = sale("needs_answer", Samples.packQuestion, id = "sale-1")
        val sale2 = sale("flagged", id = "sale-2", paid = 2800, lines = Samples.savedLines.take(1))
        var s =
            fold(
                words("one Bournvita", "u1"),
                CounterEvent.Partial("tata"),
                CounterEvent.HeardApplied("u1", heard(counter("bournvita_500").copy(cashTotalPaise = 24500))),
                CounterEvent.PaymentPosted(view(hash = "hash-1", at = 100L), payment("needs_answer", sale1, id = "pay-1")),
                CounterEvent.PaymentPosted(
                    view(hash = "hash-2", at = 200L).copy(amountPaise = 2800),
                    payment("flagged", sale2, id = "pay-2").copy(amountPaise = 2800)
                ),
                asked("phonepe-a"),
                late("hash-late-000000001")
            )
        assertTrue(s.hasSessionContent)
        assertEquals(1, s.deckCards.size)

        s = reduce(s, CounterEvent.SessionCleared(setOf("line-0"), setOf("u1")))
        assertFalse(s.hasSessionContent)
        assertTrue(s.words.isEmpty())
        assertNull(s.partial)
        assertNull(s.payment)
        assertNull(s.sale)
        assertNull(s.queued)
        assertTrue(s.recentCards.isEmpty())
        assertTrue(s.counter?.lines.orEmpty().isEmpty())
        assertEquals(Outcome.Idle, s.copy(toConfirm = emptyList()).outcome)
        // Safety: unverified alerts and Manual handoffs are preserved.
        assertEquals(listOf("phonepe-a"), s.toConfirm.map { it.hash })
        assertEquals(listOf("hash-late-000000001"), s.handoffs.map { it.hash })
    }
}
