package com.teamterra.stockbridge.shop.push

import com.teamterra.stockbridge.core.model.api.Locale
import com.teamterra.stockbridge.core.model.api.MessageOut
import com.teamterra.stockbridge.core.network.auth.StoredSession
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.core.testing.FakeTokenStore
import com.teamterra.stockbridge.core.testing.testSession
import com.teamterra.stockbridge.feature.counter.data.AlertTicket
import com.teamterra.stockbridge.feature.requests.data.AnswerResult
import com.teamterra.stockbridge.feature.requests.data.Offer
import com.teamterra.stockbridge.feature.requests.data.OfferKind
import com.teamterra.stockbridge.feature.requests.data.OfferStatus
import com.teamterra.stockbridge.shop.navigation.DeepLink
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PushHandlersTest {
    private val owner = testSession("https://api.test").copy(role = "SHOP_OWNER")
    private val helper = owner.copy(role = "HELPER")

    private val offer =
        Offer(
            id = "r1",
            shopId = "shop-1",
            kind = OfferKind.TakeClearance,
            qty = 12,
            item = "Amul Taaza 500 ml",
            itemId = null,
            batch = "B2611",
            expiryOn = null,
            vanOn = null,
            unitPricePaise = 1000
        )
    private val words =
        MessageOut(
            key = "request.take.clearance",
            locale = Locale.EN,
            text = "Take 12 Amul Taaza at ₹10 each instead of ₹17?",
            needsNativeReview = false,
            needsBrandReview = false,
            ttsAvailable = true
        )

    private fun push(type: String = "request.created", shop: String = "shop-1", user: String? = "user-1") =
        mapOf("type" to type, "shop_id" to shop, "entity_id" to "r1", "deep_link" to "stockbridge://shop/$shop/requests/r1")
            .plus(listOfNotNull(user?.let { "user_id" to it }))

    private fun handler(session: StoredSession?, found: Offer = offer, slow: Boolean = false) = PushHandler(
        FakeTokenStore(session),
        offerOf = {
            if (slow) awaitCancellation()
            ApiResult.Ok(found)
        },
        textOf = { ApiResult.Ok(words) },
        timeoutMs = 50
    )

    @Test
    fun anOwnerGetsTheSummaryWithActionsBoundToTheirLogin() = runTest {
        val out = handler(owner).handle(push()) as PushOutcome.Offer
        assertEquals(words.text, out.body)
        assertEquals("Amul Taaza 500 ml", out.title)
        val ticket = assertNotNullAnd(out.ticket)
        assertEquals(AlertTicket.of(owner), ticket.alert)
        assertEquals(12, ticket.qty)
    }

    @Test
    fun aHelperGetsTheTapOnly() = runTest {
        val out = handler(helper).handle(push()) as PushOutcome.Offer
        assertNull(out.ticket)
    }

    @Test
    fun anotherShopsPushOrNoLoginShowsNothing() = runTest {
        assertEquals(PushOutcome.Dropped, handler(owner).handle(push(shop = "shop-2")))
        assertEquals(PushOutcome.Dropped, handler(null).handle(push()))
    }

    @Test
    fun aPayloadNamingAnotherShopThanTheOffersIsDropped() = runTest {
        val owner2 = owner.copy(shopIds = listOf("shop-1", "shop-2"))
        assertEquals(PushOutcome.Dropped, handler(owner2, found = offer.copy(shopId = "shop-2")).handle(push(shop = "shop-1")))
    }

    @Test
    fun aLoginChangedWhileReadingShowsNothingOfTheOldShop() = runTest {
        val tokens = FakeTokenStore(owner)
        val handler =
            PushHandler(
                tokens,
                offerOf = {
                    tokens.save(owner.copy(userId = "user-2", token = "other"))
                    ApiResult.Ok(offer)
                },
                textOf = { ApiResult.Ok(words) },
                timeoutMs = 50
            )
        assertEquals(PushOutcome.Dropped, handler.handle(push()))
        assertEquals(false, handler.sameLogin(owner))
    }

    @Test
    fun aPushForAnotherLoginOnThisPhoneShowsNothing() = runTest {
        // Same shop, but addressed to another user (a helper who used this phone, or the login signed out).
        assertEquals(PushOutcome.Dropped, handler(owner).handle(push(user = "user-9")))
        assertEquals(PushOutcome.Dropped, handler(owner).handle(push(user = null)))
    }

    @Test
    fun theOldLoginsNotificationsGoAtEveryLoginChange() = runTest {
        val first = owner.copy(sessionId = "login-1")
        val sessions = kotlinx.coroutines.flow.MutableStateFlow<StoredSession?>(first)
        var cleared = 0
        val job = backgroundScope.launch { clearOnLoginChange(sessions) { cleared++ } }
        runCurrent()
        assertEquals(0, cleared)
        sessions.value = first.copy(token = "refreshed") // a new token for the same sign-in is the same login
        runCurrent()
        assertEquals(0, cleared)
        sessions.value = null // sign-out
        runCurrent()
        assertEquals(1, cleared)
        sessions.value = first.copy(userId = "user-2", sessionId = "login-2") // another login
        runCurrent()
        assertEquals(2, cleared)
        // Task 24: the same owner signing in again is a new login too (its own session id), even in the same second.
        sessions.value = first.copy(userId = "user-2", sessionId = "login-3")
        runCurrent()
        assertEquals(3, cleared)
        job.cancel()
    }

    @Test
    fun aResultIsShownOnlyToTheLoginTheButtonWasIssuedTo() = runTest {
        assertTrue(actions(owner).stillSignedIn(ticket))
        assertEquals(false, actions(owner.copy(token = "new-token")).stillSignedIn(ticket))
        assertEquals(false, actions(null).stillSignedIn(ticket))
    }

    @Test
    fun eachLoginGetsItsOwnActionIdentity() {
        val other = OfferTicket(requireNotNull(AlertTicket.of(owner.copy(userId = "user-2", token = "t2"))), "r1", 12)
        val relogin = OfferTicket(requireNotNull(AlertTicket.of(owner.copy(token = "t3"))), "r1", 12)
        val approve = OfferNotifier.actionKey(ticket, OfferActionReceiver.APPROVE)
        assertEquals(approve, OfferNotifier.actionKey(ticket, OfferActionReceiver.APPROVE))
        assertTrue(approve != OfferNotifier.actionKey(ticket, OfferActionReceiver.DECLINE))
        assertTrue(approve != OfferNotifier.actionKey(other, OfferActionReceiver.APPROVE))
        assertTrue(approve != OfferNotifier.actionKey(relogin, OfferActionReceiver.APPROVE))
        assertTrue(
            approve !=
                OfferNotifier.actionKey(ticket.copy(alert = ticket.alert.copy(baseUrl = "https://other.test")), OfferActionReceiver.APPROVE)
        )
    }

    @Test
    fun aSlowServerGivesAPlainNote() = runTest {
        assertEquals(PushOutcome.GenericOffer("r1", "shop-1"), handler(owner, slow = true).handle(push()))
    }

    @Test
    fun anOfferAlreadyClosedShowsNothing() = runTest {
        assertEquals(PushOutcome.Silent, handler(owner, found = offer.copy(status = OfferStatus.Withdrawn)).handle(push()))
    }

    @Test
    fun aBillThatNeedsATapOpensTheBill() = runTest {
        assertEquals(PushOutcome.Bill("r1", "shop-1"), handler(owner).handle(push(type = "sale.needs_answer")))
        assertEquals(PushOutcome.Silent, handler(owner).handle(push(type = "route.updated")))
    }

    @Test
    fun aCountWaitingForTheOwnerOpensTheCount() = runTest {
        assertEquals(PushOutcome.Count("r1", "shop-1"), handler(owner).handle(push(type = "delivery.updated")))
    }

    private val ticket = OfferTicket(requireNotNull(AlertTicket.of(owner)), "r1", 12)

    private fun actions(session: StoredSession?, result: AnswerResult = AnswerResult.Saved, seen: MutableList<Int> = mutableListOf()) =
        OfferActionHandler(FakeTokenStore(session)) { _, _, n ->
            seen += n
            result
        }

    @Test
    fun approveFromTheShadeAnswersAllForTheSameLogin() = runTest {
        val seen = mutableListOf<Int>()
        assertEquals(ActionOutcome.SavedYes, actions(owner, seen = seen).act(ticket, approve = true))
        assertEquals(ActionOutcome.SavedNo, actions(owner, seen = seen).act(ticket, approve = false))
        assertEquals(listOf(12, 0), seen)
    }

    @Test
    fun anActionForAnotherLoginOpensTheAppInstead() = runTest {
        val seen = mutableListOf<Int>()
        // Signed in again (new token), another user, another server, a helper, or signed out: nothing is sent.
        listOf(owner.copy(token = "new-token"), owner.copy(userId = "user-2"), owner.copy(baseUrl = "https://other.test"), helper, null)
            .forEach { assertEquals(ActionOutcome.OpenApp, actions(it, seen = seen).act(ticket, approve = true)) }
        assertTrue(seen.isEmpty())
    }

    @Test
    fun aClosedOrRepeatedAnswerSaysSo() = runTest {
        assertEquals(ActionOutcome.Changed, actions(owner, AnswerResult.Closed).act(ticket, approve = true))
        assertEquals(ActionOutcome.Already, actions(owner, AnswerResult.AlreadySaved).act(ticket, approve = true))
    }

    @Test
    fun deepLinksOpenOnlyTheirOwnShape() {
        assertEquals(
            DeepLink("shop-1", DeepLink.Kind.Offer, "r1"),
            DeepLink.parse("stockbridge", "shop", listOf("shop-1", "requests", "r1"))
        )
        assertEquals(DeepLink("shop-1", DeepLink.Kind.Bill, "s1"), DeepLink.parse("stockbridge", "shop", listOf("shop-1", "sales", "s1")))
        assertEquals(
            DeepLink("shop-1", DeepLink.Kind.Count, "st1"),
            DeepLink.parse("stockbridge", "shop", listOf("shop-1", "deliveries", "st1"))
        )
        assertNull(DeepLink.parse("https", "shop", listOf("shop-1", "requests", "r1")))
        assertNull(DeepLink.parse("stockbridge", "route", listOf("shop-1", "requests", "r1")))
        assertNull(DeepLink.parse("stockbridge", "shop", listOf("shop-1", "khata", "r1")))
        // The daily expiry alert (task 23) opens Stock on Expiring, and nothing else under stock.
        assertEquals(
            DeepLink("shop-1", DeepLink.Kind.Stock, "expiring"),
            DeepLink.parse("stockbridge", "shop", listOf("shop-1", "stock", "expiring"))
        )
        assertNull(DeepLink.parse("stockbridge", "shop", listOf("shop-1", "stock", "lot-1")))
        assertNull(DeepLink.parse("stockbridge", "shop", listOf("shop-1", "requests")))
    }

    private fun <T> assertNotNullAnd(value: T?): T {
        assertNotNull(value)
        return value!!
    }
}
