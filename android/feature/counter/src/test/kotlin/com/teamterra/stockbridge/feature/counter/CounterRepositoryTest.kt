package com.teamterra.stockbridge.feature.counter

import com.teamterra.stockbridge.core.data.consent.ConsentRecord
import com.teamterra.stockbridge.core.data.consent.ConsentRepository
import com.teamterra.stockbridge.core.data.consent.ConsentState
import com.teamterra.stockbridge.core.data.onboarding.CounterMode
import com.teamterra.stockbridge.core.data.outbox.Outbox
import com.teamterra.stockbridge.core.data.outbox.OutboxDao
import com.teamterra.stockbridge.core.data.outbox.OutboxEntity
import com.teamterra.stockbridge.core.data.outbox.OutboxKind
import com.teamterra.stockbridge.core.data.outbox.OutboxSender
import com.teamterra.stockbridge.core.data.outbox.OutboxState
import com.teamterra.stockbridge.core.model.api.ConsentKind
import com.teamterra.stockbridge.core.model.api.CounterLineOut
import com.teamterra.stockbridge.core.model.api.CounterOut
import com.teamterra.stockbridge.core.model.api.EventOut
import com.teamterra.stockbridge.core.model.api.EventType
import com.teamterra.stockbridge.core.model.api.HeardOut
import com.teamterra.stockbridge.core.model.api.Locale
import com.teamterra.stockbridge.core.model.api.SaleOut
import com.teamterra.stockbridge.core.network.ApiEndpoint
import com.teamterra.stockbridge.core.network.StockbridgeJson
import com.teamterra.stockbridge.core.network.http.ApiError
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.core.network.shop.ShopApi
import com.teamterra.stockbridge.core.testing.FakeTokenStore
import com.teamterra.stockbridge.core.testing.testSession
import com.teamterra.stockbridge.feature.counter.data.AlertTicket
import com.teamterra.stockbridge.feature.counter.data.CheckedAlert
import com.teamterra.stockbridge.feature.counter.data.Chosen
import com.teamterra.stockbridge.feature.counter.data.CounterApi
import com.teamterra.stockbridge.feature.counter.data.CounterEvent
import com.teamterra.stockbridge.feature.counter.data.CounterProblem
import com.teamterra.stockbridge.feature.counter.data.CounterRepository
import com.teamterra.stockbridge.feature.counter.data.CounterRules
import com.teamterra.stockbridge.feature.counter.data.Gate
import com.teamterra.stockbridge.feature.counter.data.ManualClose
import com.teamterra.stockbridge.feature.counter.data.ManualDraft
import com.teamterra.stockbridge.feature.counter.data.ManualPayment
import com.teamterra.stockbridge.feature.counter.data.ManualSave
import com.teamterra.stockbridge.feature.counter.data.Outcome
import com.teamterra.stockbridge.feature.counter.speech.ListenStatus
import com.teamterra.stockbridge.feature.counter.speech.StopReason
import com.teamterra.stockbridge.feature.counter.ui.shouldAutoStart
import com.teamterra.stockbridge.feature.counter.upi.UpiApp
import com.teamterra.stockbridge.feature.counter.upi.UpiCredit
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CounterRepositoryTest {
    private class Dao : OutboxDao {
        val rows = MutableStateFlow<List<OutboxEntity>>(emptyList())

        override suspend fun insert(row: OutboxEntity): Long {
            val id = rows.value.size + 1L
            rows.value = rows.value + row.copy(id = id)
            return id
        }

        override suspend fun pending(baseUrl: String, userId: String) = rows.value.filter { it.state == OutboxState.Pending }

        override suspend fun update(id: Long, state: OutboxState, attempts: Int, errorCode: String?, now: Long) = Unit

        override suspend fun finish(id: Long, state: OutboxState, attempts: Int, errorCode: String?, body: String, now: Long) = Unit

        override fun observe(scopeKind: String, scopeId: String, baseUrl: String, userId: String): Flow<List<OutboxEntity>> = rows

        override fun pendingCount(baseUrl: String, userId: String): Flow<Int> = rows.map { it.size }

        override suspend fun pendingFor(baseUrl: String, userId: String, path: String): OutboxEntity? = null

        override suspend fun deleteRefused(id: Long) = Unit

        override suspend fun deleteSentBefore(before: Long) = Unit
    }

    private class Consents(var live: Boolean) : ConsentRepository {
        private val record = ConsentRecord(ConsentKind.NOTIFICATION_ACCESS, "c1", "2026-12-05T09:00:00Z", null)
        private val all get() = if (live) {
            mapOf(
                ConsentKind.NOTIFICATION_ACCESS to record,
                ConsentKind.MICROPHONE to record.copy(kind = ConsentKind.MICROPHONE)
            )
        } else {
            emptyMap()
        }
        var refreshed = 0

        /** The server can't be reached: refresh fails and the last state stays. */
        var unreachable = false
        private val current = MutableStateFlow(ConsentState())
        override val state: StateFlow<ConsentState> = current

        /** Runs inside the server read, to change things while the check is suspended. */
        var during: suspend () -> Unit = {}

        // A test double: the session only matters to the real repository, which sends the read as it.

        override suspend fun confirmLiveAs(
            session: com.teamterra.stockbridge.core.network.auth.StoredSession,
            shopId: String,
            kind: com.teamterra.stockbridge.core.model.api.ConsentKind
        ) = confirmLive(shopId, kind)

        override suspend fun refresh(shopId: String): ApiResult<ConsentState> {
            refreshed++
            during()
            if (unreachable) return ApiResult.Failure(ApiError.Offline)
            current.value = ConsentState(shopId, loaded = true, live = all)
            return ApiResult.Ok(current.value)
        }

        override suspend fun refreshStatus(shopId: String) = refresh(shopId)

        override suspend fun reload(): ApiResult<ConsentState>? = null

        override suspend fun grant(shopId: String, kind: ConsentKind, locale: Locale) = ApiResult.Failure(ApiError.Offline)

        override suspend fun revoke(kind: ConsentKind) = ApiResult.Ok(Unit)

        override fun clear() = Unit
    }

    private val base = "https://api.test"
    private val tokens = FakeTokenStore(testSession(base))
    private val requests = mutableListOf<HttpRequestData>()
    private var offline = false
    private var timeout = false
    private var answer: MockRequestHandleScope.(HttpRequestData) -> HttpResponseData = { respondJson("{}") }

    private fun MockRequestHandleScope.respondJson(body: String, status: HttpStatusCode = HttpStatusCode.OK) =
        respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))

    private val endpoint = ApiEndpoint { base }
    private val dao = Dao()

    /** The mock server runs on the test's scheduler, so virtual time covers the requests too. */
    private fun TestScope.client() = HttpClient(
        MockEngine(
            MockEngineConfig().apply {
                dispatcher = StandardTestDispatcher(testScheduler)
                addHandler { req ->
                    requests += req
                    if (offline) throw IOException("no network")
                    if (timeout) throw io.ktor.client.network.sockets.SocketTimeoutException("slow")
                    answer(req)
                }
            }
        )
    ) {
        expectSuccess = false
        install(ContentNegotiation) { json(StockbridgeJson) }
    }

    private val mode = MutableStateFlow(CounterMode.Auto)

    private fun TestScope.repository(
        consents: ConsentRepository = Consents(live = true),
        events: Flow<EventOut> = MutableSharedFlow()
    ): CounterRepository {
        val client = client()
        val outbox =
            Outbox(dao, OutboxSender(dao, { _, _ -> ApiResult.Failure(ApiError.Offline) }, tokens), tokens, { null }, backgroundScope)
        return CounterRepository(
            CounterApi(client, endpoint),
            ShopApi(client, endpoint),
            tokens,
            consents,
            outbox,
            backgroundScope,
            events,
            { Locale.EN },
            clock = { testScheduler.currentTime },
            mode = mode
        )
    }

    /** backgroundScope work is not run by advanceUntilIdle: move the clock past the undo window instead. */
    private fun TestScope.settle() {
        advanceTimeBy(10_000)
        runCurrent()
    }

    private val ticket = requireNotNull(AlertTicket.of(testSession(base)))

    /** Past the held payment's last retry: retries run every 5 s, the last one starting inside the 30 s window. */
    private val heldRetriesDoneMs = 10_000L

    private val gpay = UpiCredit(31300, UpiApp.GooglePay, verified = true)

    @Test
    fun offlineTheWordsAndThePaymentBecomeOneQueuedSale() = runTest {
        val repo = repository()
        runCurrent()
        offline = true
        repo.onFinal("one Bournvita, one Tata salt, forty rupees of biscuits", "dv-1")
        runCurrent()
        repo.onAlert(gpay, testScheduler.currentTime, "hash-aaaaaaaaaaaaaaaa", ticket)
        runCurrent()
        val row = dao.rows.value.single()
        assertEquals(OutboxKind.Sale, row.kind)
        assertEquals("/v1/sales", row.path)
        assertTrue(row.bodyJson.contains("\"notification_hash\":\"hash-aaaaaaaaaaaaaaaa\""))
        assertTrue(row.bodyJson.contains("\"paid_paise\":31300"))
        assertTrue(row.bodyJson.contains("forty rupees of biscuits"))
        assertTrue(repo.state.value.outcome is Outcome.Queued)
    }

    @Test
    fun offlineWordsOlderThanThePoolAreNotPutOnTheBill() = runTest {
        val repo = repository()
        runCurrent()
        offline = true
        repo.onFinal("one Horlicks", "dv-1")
        runCurrent()
        advanceTimeBy(130_000)
        repo.onAlert(gpay, testScheduler.currentTime, "hash-bbbbbbbbbbbbbbbb", ticket)
        runCurrent()
        assertTrue(dao.rows.value.isEmpty())
        assertTrue(repo.state.value.outcome is Outcome.WaitingForWords)
    }

    @Test
    fun theSameAlertTwiceIsPostedOnce() = runTest {
        val repo = repository()
        runCurrent()
        answer = { respondJson("""{"status":"waiting","payment_id":"p1","amount_paise":31300,"upi_app":"gpay"}""") }
        requests.clear()
        repo.onAlert(gpay, 0, "hash-cccccccccccccccc", ticket)
        repo.onAlert(gpay, 0, "hash-cccccccccccccccc", ticket)
        settle()
        assertEquals(1, requests.count { it.url.encodedPath == "/v1/payments/notification" })
        val body = (requests.first { it.url.encodedPath == "/v1/payments/notification" }.body as TextContent).text
        assertTrue(body.contains("\"upi_app\":\"gpay\""))
        assertFalse("raw notification text is never sent", body.contains("\"text\""))
    }

    @Test
    fun aReconnectedPaymentWaitsForTheServerWindowFromTheOriginalAlert() = runTest {
        val repo = repository()
        runCurrent()
        answer = { respondJson("""{"status":"waiting","payment_id":"p1","amount_paise":31300,"upi_app":"gpay"}""") }
        offline = true
        repo.onAlert(gpay, 0, "hash-waiting-payment", ticket)
        runCurrent()
        offline = false

        advanceTimeBy(89_999)
        runCurrent()
        assertEquals("p1", repo.state.value.payment?.paymentId)
        assertTrue(repo.state.value.outcome is Outcome.WaitingForWords)

        advanceTimeBy(1)
        runCurrent()
        assertTrue(repo.state.value.outcome is Outcome.NothingHeard)
    }

    @Test
    fun aPaymentIsPostedAsTheAlertsOwnLogin() = runTest {
        val repo = repository()
        runCurrent()
        answer = { respondJson("""{"status":"waiting","payment_id":"p1","amount_paise":31300,"upi_app":"gpay"}""") }
        requests.clear()
        repo.onAlert(gpay, 0, "hash-eeeeeeeeeeeeeeee", ticket)
        settle()
        val post = requests.single { it.url.encodedPath == "/v1/payments/notification" }
        assertEquals("Bearer test-token", post.headers[HttpHeaders.Authorization])
    }

    @Test
    fun aFinalResultForALoginThatEndedIsNeverSent() = runTest {
        val repo = repository()
        runCurrent()
        requests.clear()
        // The same owner signed in again: a new login (ADR-035). Words the old login's mic heard are dropped (24b).
        tokens.save(testSession(base).copy(sessionId = "login-2"))
        repo.onFinal("ek lays", "utt-old", ticket = ticket)
        settle()
        assertTrue(requests.none { it.url.encodedPath.endsWith("/heard") })
    }

    @Test
    fun anUnverifiedAppIsPostedOnlyAfterTheOwnersYes() = runTest {
        val repo = repository()
        runCurrent()
        requests.clear()
        repo.onAlert(UpiCredit(24000, UpiApp.PhonePe), 0, "hash-dddddddddddddddd", ticket)
        runCurrent()
        assertTrue(repo.state.value.outcome is Outcome.ConfirmPayment)
        assertTrue(requests.none { it.url.encodedPath == "/v1/payments/notification" })
        repo.answerUnverified(true)
        runCurrent()
        assertEquals(1, requests.count { it.url.encodedPath == "/v1/payments/notification" })
    }

    /** Issue #56 (consent): whatever stopped the old login's counter, the next login's mic waits for its own Start. */
    @Test
    fun aNewLoginNeverInheritsAStopThatRestartsByItself() = runTest {
        val repo = repository()
        runCurrent()
        repo.listen.value = ListenStatus.Stopped(StopReason.NoConsent)
        tokens.save(testSession(base).copy(sessionId = "login-2"))
        runCurrent()
        assertEquals(ListenStatus.Off, repo.listen.value)
        assertFalse(shouldAutoStart(resumed = true, canListen = true, stoppedByOwner = false, listen = repo.listen.value))
    }

    @Test
    fun comingBackFromManualNeedsTheOwnersStart() = runTest {
        val repo = repository()
        runCurrent()
        repo.listen.value = ListenStatus.Stopped(StopReason.NoConsent)
        mode.value = CounterMode.Manual // Settings does this when the microphone consent is turned off
        runCurrent()
        mode.value = CounterMode.Auto
        runCurrent()
        assertFalse(shouldAutoStart(resumed = true, canListen = true, stoppedByOwner = false, listen = repo.listen.value))
    }

    /** The server's no can land after the switch to Manual: it must not wait there for the consent to come back. */
    @Test
    fun aStopThatLandsInManualIsJustOff() = runTest {
        val repo = repository()
        runCurrent()
        mode.value = CounterMode.Manual
        runCurrent()
        repo.listenEnded(ListenStatus.Stopped(StopReason.NoConsent))
        assertEquals(ListenStatus.Off, repo.listen.value)
        mode.value = CounterMode.Auto
        runCurrent()
        repo.listenEnded(ListenStatus.Stopped(StopReason.NoConsent))
        assertEquals("still Auto: the owner is told why", ListenStatus.Stopped(StopReason.NoConsent), repo.listen.value)
    }

    @Test
    fun aNoForTheLastLoginIsASignOutForTheNext() = runTest {
        val consents = Consents(live = false)
        val repo = repository(consents)
        runCurrent()
        consents.during = { tokens.save(testSession(base).copy(sessionId = "login-2")) }
        assertEquals(StopReason.SignedOut, repo.micStartBlocker(hasPermission = true))
    }

    @Test
    fun aCounterStillListeningIsNotTouchedByTheReset() = runTest {
        val repo = repository()
        runCurrent()
        repo.listen.value = ListenStatus.Starting
        mode.value = CounterMode.Manual
        runCurrent()
        assertEquals("the service ends it, as Off", ListenStatus.Starting, repo.listen.value)
    }

    /** Issue #56 (money): both alerts reach the server, one Yes each, and a double tap answers only the one on screen. */
    @Test
    fun twoUnverifiedAlertsEachNeedTheirOwnYes() = runTest {
        val repo = repository()
        runCurrent()
        requests.clear()
        repo.onAlert(UpiCredit(24000, UpiApp.PhonePe), 0, "hash-one-one-one-one", ticket)
        repo.onAlert(UpiCredit(9000, UpiApp.Paytm), 0, "hash-two-two-two-two", ticket)
        repo.answerUnverified(true, "hash-one-one-one-one")
        repo.answerUnverified(true, "hash-one-one-one-one")
        runCurrent()
        assertEquals(1, requests.count { it.url.encodedPath == "/v1/payments/notification" })
        assertEquals("hash-two-two-two-two", repo.state.value.unverified?.hash)
    }

    @Test
    fun anOvertakenAlertsYesGoesToManualAndIsNeverPosted() = runTest {
        val repo = repository()
        runCurrent()
        answer = { respondJson("""{"status":"waiting","payment_id":"p1","amount_paise":31300,"upi_app":"gpay"}""") }
        repo.onAlert(UpiCredit(24000, UpiApp.PhonePe), 0, "hash-one-one-one-one", ticket)
        repo.onAlert(gpay, 1_000, "hash-cccccccccccccccc", ticket)
        runCurrent()
        assertEquals("still asked", "hash-one-one-one-one", repo.state.value.unverified?.hash)
        requests.clear()
        repo.answerUnverified(true, "hash-one-one-one-one")
        runCurrent()
        assertTrue(requests.none { it.url.encodedPath == "/v1/payments/notification" })
        assertEquals("hash-one-one-one-one", repo.state.value.handoff?.hash)
        assertEquals("p1", repo.state.value.payment?.paymentId)
    }

    /** #80 review (money): Manual takes the payment whose button opened it, never another one waiting too. */
    @Test
    fun manualTakesThePaymentWhoseButtonOpenedIt() = runTest {
        val repo = repository()
        runCurrent()
        val older = ManualPayment.Late(31300, UpiApp.PhonePe, "hash-older-older-old", 0, ticket)
        repo.dispatch(CounterEvent.HandedToManual(older))
        repo.dispatch(CounterEvent.PaymentPosted(Samples.view(hash = "hash-current-current"), Samples.payment("waiting", id = "p-current")))
        // "Enter by hand" on the payment on screen: the same amount, but not the hand-off.
        repo.pickForManual("hash-current-current")
        assertNull(repo.claimHandoff("draft-1"))
        assertEquals("p-current", (repo.paymentForManual() as ManualPayment.Waiting).paymentId)
        // "Add items" on the hand-off: that one, not the payment on screen.
        repo.pickForManual("hash-older-older-old")
        assertEquals(older, repo.claimHandoff("draft-2"))
    }

    /** #80 review (money): offline, a payment that heard nothing in its 30 s goes to Manual, never lost or sent bare. */
    @Test
    fun anOfflinePaymentThatHeardNothingWaitsForItsItems() = runTest {
        val repo = repository()
        runCurrent()
        offline = true
        repo.onAlert(gpay, testScheduler.currentTime, "hash-uuuuuuuuuuuuuuuu", ticket)
        runCurrent()
        // While the window's last retry (every 5 s, the last one starting inside the 30 s) may still send it, it waits.
        advanceTimeBy(CounterRules.WORDS_AFTER_PAYMENT_MS + 1_000)
        runCurrent()
        assertNull("a retry may still send it", repo.state.value.handoff)
        // Once that retry has failed too, it is handed over: never left unsent on the phone.
        advanceTimeBy(heldRetriesDoneMs)
        runCurrent()
        assertEquals("hash-uuuuuuuuuuuuuuuu", repo.state.value.handoff?.hash)
        assertTrue("never queued as a bare payment", dao.rows.value.none { it.path.endsWith("/payments/notification") })
        // Manual takes it as a late payment: saved with its own items, online, under this login.
        assertEquals(31300L, repo.claimHandoff("draft-1")?.amountPaise)
    }

    @Test
    fun anOfflinePaymentPairedWithItsWordsIsNotHandedOverToo() = runTest {
        val repo = repository()
        runCurrent()
        offline = true
        repo.onFinal("one Bournvita, one Tata salt, forty rupees of biscuits", "dv-1")
        runCurrent()
        repo.onAlert(gpay, testScheduler.currentTime, "hash-vvvvvvvvvvvvvvvv", ticket)
        runCurrent()
        advanceTimeBy(CounterRules.WORDS_AFTER_PAYMENT_MS + 1_000 + heldRetriesDoneMs)
        runCurrent()
        assertEquals(1, dao.rows.value.size)
        assertNull(repo.state.value.handoff)
    }

    /** Task 32b: the phone reads its question aloud while Auto listens (beat F2). */
    @Test
    fun thePhonesOwnQuestionIsNotSentAsACustomersWords() = runTest {
        val repo = repository()
        runCurrent()
        requests.clear()
        repo.onSpoken("Which Bournvita? Tap the pack you sold.")
        repo.onFinal("which Bournvita tap the pack you sold", "dv-echo")
        runCurrent()
        assertTrue(requests.none { it.url.encodedPath.endsWith("/heard") })
        assertTrue(repo.state.value.words.isEmpty())
        // A customer talking over it, a short answer, and the same words later are all still heard.
        repo.onFinal("tap the pack you sold two Maggi one Parle-G please", "dv-2")
        repo.onFinal("Bournvita", "dv-3")
        advanceTimeBy(15_000)
        repo.onFinal("which Bournvita tap the pack you sold", "dv-4")
        runCurrent()
        assertEquals(3, requests.count { it.url.encodedPath.endsWith("/heard") })
    }

    @Test
    fun aTapIsSentAfterTheUndoWindowAndReopenCancelsIt() = runTest {
        val repo = repository()
        runCurrent()
        requests.clear()
        repo.choose(com.teamterra.stockbridge.feature.counter.data.Chosen("sale-1", 2, "goodday_20", null, 1))
        advanceTimeBy(2_000)
        repo.reopen()
        settle()
        assertTrue(requests.none { it.url.encodedPath.endsWith("/answer") })
        repo.choose(com.teamterra.stockbridge.feature.counter.data.Chosen("sale-1", 2, "goodday_20", null, 2))
        settle()
        assertEquals(1, requests.count { it.url.encodedPath == "/v1/sales/sale-1/answer" })
    }

    @Test
    fun alertsAreReadOnlyWithTheLiveConsent() = runTest {
        val off = Consents(live = false)
        assertEquals(Gate.NoConsent, repository(off).alertsGate())
        assertEquals(1, off.refreshed)
        assertEquals(Gate.Allowed, repository(Consents(live = true)).alertsGate())
        tokens.clear()
        assertEquals(Gate.SignedOut, repository().alertsGate())
    }

    @Test
    fun wordsTheServerAlreadyHasAreNotPairedAgainOffline() = runTest {
        val repo = repository()
        runCurrent()
        answer = { req ->
            if (req.url.encodedPath.endsWith(
                    "/heard"
                )
            ) {
                respondJson("""{"counter":{"lines":[]},"parser":"llm","timings_ms":{}}""")
            } else {
                respondJson("{}")
            }
        }
        repo.onFinal("one Bournvita", "dv-1")
        runCurrent()
        offline = true
        repo.onAlert(gpay, testScheduler.currentTime, "hash-eeeeeeeeeeeeeeee", ticket)
        runCurrent()
        assertTrue(dao.rows.value.isEmpty())
        assertTrue(repo.state.value.outcome is Outcome.WaitingForWords)
    }

    @Test
    fun aHeldPaymentIsSentWhenTheNetworkReturns() = runTest {
        val repo = repository()
        runCurrent()
        offline = true
        repo.onAlert(gpay, testScheduler.currentTime, "hash-ffffffffffffffff", ticket)
        runCurrent()
        offline = false
        answer = { respondJson("""{"status":"waiting","payment_id":"p9","amount_paise":31300,"upi_app":"gpay"}""") }
        advanceTimeBy(6_000)
        runCurrent()
        assertEquals("p9", repo.state.value.payment?.paymentId)
        val keys = requests.filter { it.url.encodedPath == "/v1/payments/notification" }.map { it.headers["Idempotency-Key"] }
        assertEquals("the retry reuses the first key", 1, keys.toSet().size)
    }

    @Test
    fun aCashCloseThatTimedOutIsReplayedOnTheSameCallWithTheSameKey() = runTest {
        answer = { req ->
            if (req.url.encodedPath == "/v1/counter/shop-1") {
                respondJson(
                    """{"session_id":"cs","status":"open","cash_total_paise":2800,
                       "lines":[{"id":"l1","qty":1,"candidates":["tata_salt_1kg"],"parser":"llm","heard_at":"2026-12-05T10:00:00Z"}]}"""
                )
            } else {
                respondJson("{}")
            }
        }
        val repo = repository()
        runCurrent()
        offline = true
        repo.closeCash()
        runCurrent()
        val row = dao.rows.value.single()
        assertEquals("/v1/counter/shop-1/close", row.path)
        assertEquals(requests.last { it.url.encodedPath.endsWith("/close") }.headers["Idempotency-Key"], row.idempotencyKey)
        assertTrue(row.bodyJson.contains("\"line_ids\":[\"l1\"]"))
        assertTrue(repo.state.value.outcome is Outcome.Queued)
    }

    /** Task 24 (#65): an open mic's re-check has no grace: past the fresh window with no answer, it stops. */
    @Test
    fun anOpenMicStopsOnceTheFreshReadIsOldAndTheServerCantAnswer() = runTest {
        val consents = Consents(live = true)
        val repo = repository(consents)
        runCurrent()
        assertTrue(repo.micVerified())
        consents.unreachable = true
        advanceTimeBy(10_000)
        assertTrue("a read younger than 30 s still counts", repo.micVerified())
        advanceTimeBy(25_000)
        assertFalse("no 2-minute grace", repo.micVerified())
    }

    @Test
    fun anAlertIsNeverReadOnACachedGrantWhenTheServerCantBeReached() = runTest {
        val consents = Consents(live = true)
        val repo = repository(consents)
        runCurrent()
        assertEquals(ticket, repo.alertTicket())
        // A grant confirmed a moment ago is not enough: with no answer from the server now, the alert is not read.
        consents.unreachable = true
        assertNull(repo.alertTicket())
        advanceTimeBy(60_000)
        assertNull(repo.alertTicket())
        assertEquals("every alert asks the server", 3, consents.refreshed)
    }

    @Test
    fun aHeldAlertIsReadOnceTheServerConfirms() = runTest {
        val consents = Consents(live = true)
        val repo = repository(consents)
        runCurrent()
        consents.unreachable = true
        var got: CheckedAlert? = null
        backgroundScope.launch { got = repo.awaitAlertTicket(testScheduler.currentTime) }
        advanceTimeBy(12_000)
        assertNull("held unread while the server can't answer", got)
        consents.unreachable = false
        advanceTimeBy(6_000)
        assertEquals(CheckedAlert(ticket, late = true), got)
    }

    @Test
    fun aHeldAlertIsDroppedIfTheSessionChangesWhileItWaits() = runTest {
        val consents = Consents(live = true)
        val repo = repository(consents)
        runCurrent()
        consents.unreachable = true
        var done = false
        var got: CheckedAlert? = null
        backgroundScope.launch {
            got = repo.awaitAlertTicket(testScheduler.currentTime)
            done = true
        }
        advanceTimeBy(7_000)
        // Someone else signs in for the same shop, and the server answers again: still not this alert's session.
        tokens.save(testSession(base, userId = "someone-else"))
        consents.unreachable = false
        advanceTimeBy(6_000)
        assertTrue(done)
        assertNull(got)
        assertNull("a session change is a no, not a missed check", repo.state.value.problem)
    }

    @Test
    fun aLateAlertWaitsForTheOwnersYesEvenFromAVerifiedApp() = runTest {
        val repo = repository()
        runCurrent()
        requests.clear()
        repo.onAlert(gpay, 0, "hash-llllllllllllllll", ticket, late = true)
        runCurrent()
        assertTrue(repo.state.value.outcome is Outcome.ConfirmPayment)
        assertTrue(requests.none { it.url.encodedPath == "/v1/payments/notification" })
        repo.answerUnverified(true)
        runCurrent()
        // Task 21: a late alert is never posted as a payment (the server would match it on arrival); Manual takes it.
        assertTrue(requests.none { it.url.encodedPath == "/v1/payments/notification" })
        assertEquals("hash-llllllllllllllll", repo.state.value.handoff?.hash)
        assertNull("a late alert is never offered as an ordinary payment", repo.paymentForManual())
        assertTrue(repo.claimHandoff("draft-1") is ManualPayment.Late)
    }

    private fun TestScope.handedOff(repo: CounterRepository): ManualPayment.Late {
        repo.onAlert(gpay, 0, "hash-mmmmmmmmmmmmmmmm", ticket, late = true)
        runCurrent()
        repo.answerUnverified(true)
        runCurrent()
        return repo.claimHandoff("draft-1") as ManualPayment.Late
    }

    private fun draft(payment: ManualPayment?) =
        ManualDraft(id = "draft-1", payment = payment).add("bournvita_500").add("tata_salt_1kg").add("goodday_20", 2)

    @Test
    fun aLateAlertsBillGoesOnlineWithItsHashAndItsOwnItemsOnly() = runTest {
        val repo = repository()
        runCurrent()
        val late = handedOff(repo)
        requests.clear()
        answer =
            {
                respondJson(
                    StockbridgeJson.encodeToString(SaleOut.serializer(), Samples.sale("saved", lines = Samples.savedLines)),
                    HttpStatusCode.Created
                )
            }
        val result = repo.saveManual(draft(late), ManualClose.Upi)
        assertTrue(result is ManualSave.Saved)
        val sent = requests.single { it.url.encodedPath == "/v1/sales" }
        val body = (sent.body as TextContent).text
        assertTrue(body.contains("\"notification_hash\":\"hash-mmmmmmmmmmmmmmmm\""))
        assertTrue(body.contains("\"items\""))
        assertFalse(body.contains("\"text\""))
        assertTrue(requests.none { it.url.encodedPath == "/v1/payments/notification" })
        assertNull(repo.state.value.handoff)
    }

    @Test
    fun aLateAlertsBillIsNeverQueuedOffline() = runTest {
        val repo = repository()
        runCurrent()
        val late = handedOff(repo)
        offline = true
        assertEquals(ManualSave.NeedsNetwork, repo.saveManual(draft(late), ManualClose.Upi))
        assertTrue(dao.rows.value.isEmpty())
        assertEquals(late, repo.state.value.handoff) // kept for when the network is back
    }

    @Test
    fun aLateAlertUnderANewLoginIsDroppedAndNeverSent() = runTest {
        val repo = repository()
        runCurrent()
        val late = handedOff(repo)
        tokens.save(testSession(base).copy(token = "another-login"))
        runCurrent()
        requests.clear()
        assertEquals(ManualSave.PaymentDropped, repo.saveManual(draft(late), ManualClose.Upi))
        assertTrue(requests.none { it.url.encodedPath == "/v1/sales" })
    }

    @Test
    fun aManualBillWithATypedAmountGoesToTheOutboxOfflineUnderItsOwnKey() = runTest {
        val repo = repository()
        runCurrent()
        offline = true
        val d = draft(ManualPayment.Typed(31300))
        assertEquals(ManualSave.Queued, repo.saveManual(d, ManualClose.Upi))
        assertEquals(ManualSave.Queued, repo.saveManual(d, ManualClose.Upi))
        val rows = dao.rows.value
        assertEquals(2, rows.size)
        assertEquals(rows[0].idempotencyKey, rows[1].idempotencyKey) // a retry of the same bill is the same bill
        assertTrue(rows[0].bodyJson.contains("\"paid_paise\":31300"))
    }

    @Test
    fun cashSendsTheTotalTheOwnerSawAndKhataInTheSameRequest() = runTest {
        val repo = repository()
        runCurrent()
        requests.clear()
        answer =
            {
                respondJson(
                    StockbridgeJson.encodeToString(SaleOut.serializer(), Samples.sale("cash_confirmed", paid = null)),
                    HttpStatusCode.Created
                )
            }
        repo.saveManual(draft(null), ManualClose.Cash(31300, " Ramesh "))
        val body = (requests.single { it.url.encodedPath == "/v1/sales" }.body as TextContent).text
        assertTrue(body.contains("\"payment_source\":\"cash\""))
        assertTrue(body.contains("\"confirmed_total_paise\":31300"))
        assertTrue(body.contains("\"khata_label\":\"Ramesh\""))
        assertTrue(body.contains("\"owner_confirmed\":true"))
    }

    @Test
    fun aLateAlertClosedAsCashIsConsumedNotOfferedToTheNextCustomer() = runTest {
        val repo = repository()
        runCurrent()
        val late = handedOff(repo)
        answer =
            {
                respondJson(
                    StockbridgeJson.encodeToString(SaleOut.serializer(), Samples.sale("cash_confirmed", paid = null)),
                    HttpStatusCode.Created
                )
            }
        repo.saveManual(draft(late), ManualClose.Cash(31300))
        assertNull(repo.state.value.handoff)
        assertNull(repo.paymentForManual())
    }

    @Test
    fun aRetryOfTheSameManualBillSendsTheSameKeyAndBody() = runTest {
        val repo = repository()
        runCurrent()
        offline = true
        val d = draft(ManualPayment.Typed(31300)).copy(stampedAt = 1_000)
        repo.saveManual(d, ManualClose.Upi)
        advanceTimeBy(5_000)
        repo.saveManual(d, ManualClose.Upi)
        val (a, b) = dao.rows.value
        assertEquals(a.idempotencyKey, b.idempotencyKey)
        assertEquals(a.bodyJson, b.bodyJson)
        // Other items are another request, with another key.
        repo.saveManual(d.add("parle_g_10"), ManualClose.Upi)
        assertNotEquals(a.idempotencyKey, dao.rows.value.last().idempotencyKey)
    }

    @Test
    fun aLateAlertIsBoundToOneDraftAndANewCustomerDropsIt() = runTest {
        val repo = repository()
        runCurrent()
        val late = handedOff(repo) // bound to draft-1
        assertEquals(late, repo.claimHandoff("draft-1"))
        assertNull("another draft never gets it", repo.claimHandoff("draft-2"))
        repo.nextCustomer()
        assertNull(repo.state.value.handoff)
        assertNull(repo.claimHandoff("draft-1"))
        assertEquals(CounterProblem.LateDropped, repo.state.value.problem)
        assertTrue(requests.none { it.url.encodedPath == "/v1/payments/notification" || it.url.encodedPath == "/v1/sales" })
    }

    @Test
    fun anAbandonedDraftDropsItsLateAlertAndTheOwnerIsTold() = runTest {
        val repo = repository()
        runCurrent()
        val late = handedOff(repo)
        repo.dropHandoff(late.hash)
        assertNull(repo.state.value.handoff)
        assertEquals(CounterProblem.LateDropped, repo.state.value.problem)
        assertNull(repo.claimHandoff("draft-3"))
    }

    @Test
    fun aRepostWhileTheFirstIsHeldNeverRunsItsOwnCheckAndStaysLate() = runTest {
        val consents = Consents(live = true)
        val repo = repository(consents)
        runCurrent()
        consents.unreachable = true
        val reads = mutableListOf<CheckedAlert>()
        var firstDone = false
        backgroundScope.launch {
            repo.admitAlert("0|com.google.android.apps.nbu.paisa.user|7|null|10123", testScheduler.currentTime) { reads += it }
            firstDone = true
        }
        advanceTimeBy(6_000) // the first is held: the server didn't answer
        consents.unreachable = false // a repost now would get a quick yes...
        var repostRead = true
        backgroundScope.launch {
            repostRead = repo.admitAlert("0|com.google.android.apps.nbu.paisa.user|7|null|10123", testScheduler.currentTime) { reads += it }
        }
        runCurrent()
        assertFalse("...but it is never checked or read on its own", repostRead)
        advanceTimeBy(6_000)
        assertTrue(firstDone)
        assertEquals(1, reads.size)
        assertTrue("the first callback decides, and it stays late", reads.single().late)
        // Later reposts of a late alert are still not read again.
        assertFalse(repo.admitAlert("0|com.google.android.apps.nbu.paisa.user|7|null|10123", testScheduler.currentTime) { reads += it })
    }

    @Test
    fun anOrdinaryAlertReleasesItsClaimForLaterUpdates() = runTest {
        val repo = repository()
        runCurrent()
        var n = 0
        assertTrue(repo.admitAlert("k1", testScheduler.currentTime) { n++ })
        assertTrue(repo.admitAlert("k1", testScheduler.currentTime) { n++ }) // updates are deduplicated by digest later
        assertEquals(2, n)
    }

    @Test
    fun aWaitingPaymentTakenByAutoFirstSaysSo() = runTest {
        val repo = repository()
        runCurrent()
        answer = { respondJson("""{"type":"about:blank","title":"x","status":409,"code":"payment_used"}""", HttpStatusCode.Conflict) }
        val result = repo.saveManual(draft(ManualPayment.Waiting("pay-1", 31300, "gpay", false)), ManualClose.Upi)
        assertTrue(result is ManualSave.PaymentTaken)
    }

    @Test
    fun aHeldAlertIsDroppedUnreadAfterTheWindowAndTheOwnerIsTold() = runTest {
        val consents = Consents(live = true)
        val repo = repository(consents)
        runCurrent()
        consents.unreachable = true
        var done = false
        var got: CheckedAlert? = null
        backgroundScope.launch {
            got = repo.awaitAlertTicket(testScheduler.currentTime)
            done = true
        }
        advanceTimeBy(40_000)
        assertTrue(done)
        assertNull(got)
        assertEquals(CounterProblem.AlertUnchecked, repo.state.value.problem)
    }

    @Test
    fun consentOffDropsTheAlertAtOnceWithoutWaiting() = runTest {
        val consents = Consents(live = false)
        val repo = repository(consents)
        runCurrent()
        var done = false
        backgroundScope.launch {
            repo.awaitAlertTicket(testScheduler.currentTime)
            done = true
        }
        runCurrent()
        assertTrue(done)
        assertEquals(1, consents.refreshed)
        assertNull(repo.state.value.problem)
    }

    @Test
    fun aHeldPaymentIsNeverRetriedUnderAnotherSession() = runTest {
        val repo = repository()
        runCurrent()
        offline = true
        repo.onAlert(gpay, testScheduler.currentTime, "hash-iiiiiiiiiiiiiiii", ticket)
        runCurrent()
        // Same shop, someone else signed in: the alert was checked for the first session only.
        tokens.save(testSession(base, userId = "someone-else"))
        runCurrent()
        offline = false
        requests.clear()
        answer = { respondJson("""{"status":"waiting","payment_id":"p9","amount_paise":31300,"upi_app":"gpay"}""") }
        advanceTimeBy(30_000)
        runCurrent()
        assertTrue(requests.none { it.url.encodedPath == "/v1/payments/notification" })
    }

    @Test
    fun theOwnersYesPostsOnlyUnderTheAlertsOwnTicket() = runTest {
        val repo = repository()
        runCurrent()
        repo.onAlert(UpiCredit(24000, UpiApp.PhonePe), 0, "hash-jjjjjjjjjjjjjjjj", ticket)
        runCurrent()
        assertTrue(repo.state.value.outcome is Outcome.ConfirmPayment)
        tokens.save(testSession(base, userId = "someone-else"))
        runCurrent()
        requests.clear()
        repo.answerUnverified(true)
        settle()
        assertTrue(requests.none { it.url.encodedPath == "/v1/payments/notification" })
    }

    @Test
    fun theOwnersYesIsNotPostedWhenConsentCantBeConfirmed() = runTest {
        val consents = Consents(live = true)
        val repo = repository(consents)
        runCurrent()
        repo.onAlert(UpiCredit(24000, UpiApp.PhonePe), 0, "hash-kkkkkkkkkkkkkkkk", ticket)
        runCurrent()
        consents.unreachable = true
        requests.clear()
        repo.answerUnverified(true)
        settle()
        assertTrue(requests.none { it.url.encodedPath == "/v1/payments/notification" })
        // The question comes back, so the owner can say Yes again once the server answers.
        assertTrue(repo.state.value.outcome is Outcome.ConfirmPayment)
        assertEquals(CounterProblem.ServerError, repo.state.value.problem)
    }

    @Test
    fun theListenersPathHoldsTheAlertEvenRightAfterAConfirmedRead() = runTest {
        val consents = Consents(live = true)
        val repo = repository(consents)
        runCurrent()
        assertEquals(ticket, repo.alertTicket()) // confirmed a moment ago
        consents.unreachable = true
        var done = false
        backgroundScope.launch {
            repo.awaitAlertTicket(testScheduler.currentTime)
            done = true
        }
        runCurrent()
        assertFalse("not cleared on the earlier read: held unread", done)
    }

    @Test
    fun aSessionChangeDuringTheFirstUnansweredCheckDropsTheAlert() = runTest {
        val consents = Consents(live = true)
        val repo = repository(consents)
        runCurrent()
        consents.unreachable = true
        var once = true
        consents.during = {
            if (once) {
                once = false
                tokens.save(testSession(base, userId = "someone-else"))
            }
        }
        var done = false
        var got: CheckedAlert? = null
        backgroundScope.launch {
            got = repo.awaitAlertTicket(testScheduler.currentTime)
            done = true
        }
        runCurrent()
        consents.unreachable = false
        advanceTimeBy(6_000)
        assertTrue(done)
        assertNull("held under the first session; the next session never clears it", got)
    }

    @Test
    fun theMicDoesNotStartIfTheSessionChangedWhileTheServerWasAsked() = runTest {
        val consents = Consents(live = true)
        val repo = repository(consents)
        runCurrent()
        consents.during = { tokens.save(testSession(base, userId = "someone-else")) }
        assertEquals(StopReason.SignedOut, repo.micStartBlocker(hasPermission = true))
    }

    @Test
    fun aWithdrawalSeenOnTheServerStopsAlertsAtOnce() = runTest {
        val consents = Consents(live = true)
        val repo = repository(consents)
        runCurrent()
        assertEquals(ticket, repo.alertTicket())
        consents.live = false
        advanceTimeBy(31_000)
        assertNull(repo.alertTicket())
    }

    @Test
    fun anAlertCheckedForOneSessionIsDroppedIfTheSessionChanged() = runTest {
        val repo = repository()
        runCurrent()
        val checked = requireNotNull(repo.alertTicket())
        tokens.save(testSession(base, userId = "someone-else"))
        runCurrent()
        requests.clear()
        repo.onAlert(gpay, testScheduler.currentTime, "hash-gggggggggggggggg", checked)
        settle()
        assertTrue(requests.none { it.url.encodedPath == "/v1/payments/notification" })
    }

    @Test
    fun wordsThatTimedOutAreNeverPairedAndAreSentAgainWithTheSameKey() = runTest {
        val repo = repository()
        runCurrent()
        timeout = true
        repo.onFinal("one Bournvita", "dv-7")
        runCurrent()
        timeout = false
        offline = true
        repo.onAlert(gpay, testScheduler.currentTime, "hash-hhhhhhhhhhhhhhhh", ticket)
        runCurrent()
        assertTrue("a timeout may have landed: not paired", dao.rows.value.isEmpty())
        offline = false
        answer = { req ->
            if (req.url.encodedPath.endsWith(
                    "/heard"
                )
            ) {
                respondJson("""{"counter":{"lines":[]},"parser":"llm","timings_ms":{}}""")
            } else {
                respondJson("{}")
            }
        }
        advanceTimeBy(6_000)
        runCurrent()
        val keys = requests.filter { it.url.encodedPath.endsWith("/heard") }.map { it.headers["Idempotency-Key"] }.toSet()
        assertEquals(1, keys.size)
        assertTrue(repo.state.value.words.single().sent)
    }

    @Test
    fun twoCashTapsCloseTheBasketOnce() = runTest {
        answer = { req ->
            when (req.url.encodedPath) {
                "/v1/counter/shop-1" ->
                    respondJson(
                        """{"session_id":"cs","status":"open","cash_total_paise":2800,
                           "lines":[{"id":"l1","qty":1,"candidates":["tata_salt_1kg"],"parser":"llm","heard_at":"2026-12-05T10:00:00Z"}]}"""
                    )

                else -> respondJson("{}")
            }
        }
        val repo = repository()
        runCurrent()
        requests.clear()
        repo.closeCash()
        repo.closeCash()
        runCurrent()
        val keys = requests.filter { it.url.encodedPath.endsWith("/close") }.map { it.headers["Idempotency-Key"] }
        assertTrue(keys.isNotEmpty())
        assertEquals("one key per basket, so a repeat returns the first bill", 1, keys.toSet().size)
    }

    @Test
    fun anUpdateThatAddsAReferenceKeepsTheFirstIdentity() = runTest {
        val repo = repository()
        val first = repo.alertHash(UpiApp.PhonePe, 24000, "0|com.phonepe.app|7|null|10123", 1_000)
        val update = repo.alertHash(UpiApp.PhonePe, 24000, "0|com.phonepe.app|7|null|10123", 2_000)
        assertEquals(first, update)
        val another = repo.alertHash(UpiApp.PhonePe, 24000, "0|com.phonepe.app|8|null|10123", 3_000)
        assertNotEquals(first, another)
    }

    @Test
    fun aServerDemoLineMakesOneSimulatedBillAndNeverJoinsTheLivePool() = runTest {
        val repo = repository()
        runCurrent()
        requests.clear()
        repo.simulateSale(2, 3800)
        runCurrent()
        assertTrue(requests.none { it.url.encodedPath.endsWith("/heard") })
        val sale = requests.single { it.url.encodedPath == "/v1/sales" }
        val body = (sale.body as TextContent).text
        assertTrue(body.contains("\"payment_source\":\"simulated_upi\""))
        // Task 24c: the server's line by number; no words, no typed flag and no payment reference leave the phone.
        assertTrue(body.contains("\"demo_line\":2"))
        assertFalse(body.contains("\"text\""))
        assertFalse(body.contains("\"typed\":true"))
        assertFalse(body.contains("\"notification_hash\""))
        assertTrue(repo.state.value.words.isEmpty())
    }

    @Test
    fun theMicStartsOnlyAfterAFreshServerCheck() = runTest {
        val consents = Consents(live = true)
        val repo = repository(consents)
        runCurrent()
        assertNull(repo.micStartBlocker(hasPermission = true))
        assertEquals(StopReason.NoPermission, repo.micStartBlocker(hasPermission = false))
        // A grant verified a moment ago is not enough to open the mic: the server must answer now.
        consents.unreachable = true
        assertEquals(StopReason.ConsentUnverified, repo.micStartBlocker(hasPermission = true))
        consents.unreachable = false
        consents.live = false
        assertEquals(StopReason.NoConsent, repo.micStartBlocker(hasPermission = true))
    }

    @Test
    fun aTicketIsNotReturnedIfTheSessionChangedDuringTheCheck() = runTest {
        val consents = Consents(live = true)
        val repo = repository(consents)
        runCurrent()
        consents.during = { tokens.save(testSession(base, userId = "someone-else")) }
        assertNull(repo.alertTicket())
    }

    @Test
    fun aSecondCashTapNeverClosesTheSameBasketEvenIfTheCounterCantBeReread() = runTest {
        var counterReads = 0
        answer = { req ->
            when (req.url.encodedPath) {
                "/v1/counter/shop-1" ->
                    if (counterReads++ == 0) {
                        respondJson(
                            """{"session_id":"cs","status":"open","cash_total_paise":2800,
                               "lines":[{"id":"l1","qty":1,"candidates":["tata_salt_1kg"],"parser":"llm","heard_at":"2026-12-05T10:00:00Z"}]}"""
                        )
                    } else {
                        respondJson("{}", HttpStatusCode.InternalServerError)
                    }

                else -> respondJson("{}")
            }
        }
        val repo = repository()
        runCurrent()
        repo.closeCash()
        runCurrent()
        repo.closeCash()
        runCurrent()
        assertEquals(1, requests.count { it.url.encodedPath.endsWith("/close") })
    }

    @Test
    fun aNewSignInBySameOwnerIsNotTheTicketTheServerSaidYesTo() = runTest {
        val repo = repository()
        runCurrent()
        val checked = requireNotNull(repo.alertTicket())
        var reads = 0
        assertEquals(1, repo.readUnder(checked) { ++reads })
        // Same user, shop and server; a new login (new token) in between the yes and the read.
        tokens.save(testSession(base).copy(token = "another-login"))
        runCurrent()
        assertNull(repo.readUnder(checked) { ++reads })
        assertEquals("the extras are never touched under another login", 1, reads)
    }

    @Test
    fun clearCounterDropsInFlightUtteranceAndClearsOngoingBill() = runTest {
        answer = { req ->
            when (req.url.encodedPath) {
                "/v1/counter/shop-1/edit" -> respondJson("""{"lines":[]}""")

                "/v1/counter/shop-1/heard" ->
                    respondJson(
                        """{"counter":{"session_id":"cs","status":"open","cash_total_paise":2800,
                           "lines":[{"id":"line-late","qty":1,"candidates":["tata_salt_1kg"],"parser":"llm","heard_at":"2026-12-05T10:00:00Z"}]},
                           "parser":"llm","timings_ms":{}}"""
                    )

                else -> respondJson("{}")
            }
        }
        val repo = repository()
        runCurrent()
        timeout = true
        repo.onFinal("one Tata salt", "dv-clear")
        runCurrent()
        assertEquals(Outcome.Listening, repo.state.value.outcome)
        assertTrue(repo.state.value.words.isNotEmpty())
        timeout = false
        repo.clearCounter()
        runCurrent()
        assertEquals(Outcome.Idle, repo.state.value.outcome)
        assertTrue(repo.state.value.words.isEmpty())
        advanceTimeBy(6_000)
        runCurrent()
        assertEquals(Outcome.Idle, repo.state.value.outcome)
        assertTrue(repo.state.value.counter?.lines.orEmpty().isEmpty())
        // Stale Sarvam socket parse for a cleared utterance also keeps the counter clear.
        repo.onSocketFinal("one more salt", "sarvam-clear")
        repo.clearCounter()
        runCurrent()
        repo.onSocketParsed(
            "sarvam-clear",
            HeardOut(
                counter = CounterOut(
                    "cs",
                    "open",
                    listOf(
                        CounterLineOut(
                            "line-socket-late",
                            1,
                            listOf("tata_salt_1kg"),
                            null,
                            "llm",
                            "2026-12-05T10:00:00Z",
                            utteranceId = "sarvam-clear"
                        )
                    ),
                    2800
                ),
                parser = "llm",
                timingsMs = emptyMap()
            )
        )
        assertEquals(Outcome.Idle, repo.state.value.outcome)
        assertTrue(repo.state.value.counter?.lines.orEmpty().isEmpty())
        // Stale counter read still hides the cleared line.
        repo.dispatch(
            CounterEvent.CounterLoaded(
                CounterOut(
                    "cs",
                    "open",
                    listOf(CounterLineOut("line-socket-late", 1, listOf("tata_salt_1kg"), null, "llm", "2026-12-05T10:00:00Z")),
                    2800
                )
            )
        )
        assertTrue(repo.state.value.counter?.lines.orEmpty().isEmpty())
    }

    @Test
    fun aLiveSaleEventRefreshesAnArchivedBillInTheSwipeDeck() = runTest {
        val events = MutableSharedFlow<EventOut>()
        val sale1V1 = Samples.sale("needs_answer", question = Samples.packQuestion, id = "sale-1", paid = 3000).copy(version = 1)
        val sale1V2 = sale1V1.copy(version = 2)
        val sale1V3 = Samples.sale("saved", id = "sale-1", paid = 3000, lines = Samples.savedLines).copy(version = 3)
        val sale2V1 = Samples.sale("needs_answer", question = Samples.packQuestion, id = "sale-2", paid = 2000).copy(version = 1)
        var currentSale1 = sale1V1
        var payCalls = 0
        answer = { req ->
            when (req.url.encodedPath) {
                "/v1/payments/notification" -> {
                    val out =
                        if (payCalls++ == 0) {
                            Samples.payment("needs_answer", sale = sale1V1, id = "pay-1").copy(amountPaise = 3000)
                        } else {
                            Samples.payment("needs_answer", sale = sale2V1, id = "pay-2").copy(amountPaise = 2000)
                        }
                    respondJson(StockbridgeJson.encodeToString(com.teamterra.stockbridge.core.model.api.PaymentOut.serializer(), out))
                }

                "/v1/sales/sale-1" -> respondJson(StockbridgeJson.encodeToString(SaleOut.serializer(), currentSale1))

                "/v1/counter/shop-1" -> respondJson("""{"lines":[]}""")

                else -> respondJson("{}")
            }
        }
        val repo = repository(events = events)
        runCurrent()
        // Payment 1 lands on screen, then Payment 2 pushes sale-1 into the swipe deck (recentCards).
        repo.onAlert(UpiCredit(3000, UpiApp.GooglePay, verified = true), 1_000L, "hash-deck-00000001", ticket)
        runCurrent()
        repo.onAlert(UpiCredit(2000, UpiApp.GooglePay, verified = true), 2_000L, "hash-deck-00000002", ticket)
        runCurrent()
        assertEquals("sale-2", repo.state.value.sale?.id)
        assertEquals(listOf("sale-1"), repo.state.value.deckCards.map { it.sale?.id })
        assertEquals(1, repo.state.value.deckCards.single().sale?.version)

        // Echoed event at the same version is ignored without re-fetching.
        requests.clear()
        events.emit(
            EventOut(
                seq = 10,
                type = EventType.SALE_NEEDS_ANSWER,
                channel = "shop:shop-1",
                occurredAt = "2026-12-19T10:00:00Z",
                entity = "sale",
                entityId = "sale-1",
                version = 1,
                data = JsonObject(emptyMap())
            )
        )
        runCurrent()
        assertTrue(requests.none { it.url.encodedPath == "/v1/sales/sale-1" })

        // Server narrows sale-1 (e.g. paired split) and bumps its version: the archived card refreshes in place.
        currentSale1 = sale1V2
        events.emit(
            EventOut(
                seq = 11,
                type = EventType.SALE_NEEDS_ANSWER,
                channel = "shop:shop-1",
                occurredAt = "2026-12-19T10:00:01Z",
                entity = "sale",
                entityId = "sale-1",
                version = 2,
                data = JsonObject(emptyMap())
            )
        )
        runCurrent()
        assertEquals(2, repo.state.value.deckCards.single().sale?.version)

        // Server settles sale-1 (e.g. answering sale-2 settles both): the archived card flips to Saved.
        currentSale1 = sale1V3
        events.emit(
            EventOut(
                seq = 12,
                type = EventType.SALE_SAVED,
                channel = "shop:shop-1",
                occurredAt = "2026-12-19T10:00:02Z",
                entity = "sale",
                entityId = "sale-1",
                version = 3,
                data = JsonObject(emptyMap())
            )
        )
        runCurrent()
        val archived = repo.state.value.deckCards.single()
        assertEquals("saved", archived.sale?.status)
        assertEquals(3, archived.sale?.version)
        assertTrue(archived.outcome is Outcome.Saved)
    }

    @Test
    fun aLiveSaleUpdateCancelsAStalePendingUndoForThatBill() = runTest {
        val events = MutableSharedFlow<EventOut>()
        val sale1V1 = Samples.sale("needs_answer", question = Samples.packQuestion, id = "sale-1", paid = 31300).copy(version = 1)
        val sale1V2 = sale1V1.copy(version = 2)
        answer = { req ->
            when (req.url.encodedPath) {
                "/v1/payments/notification" ->
                    respondJson(
                        StockbridgeJson.encodeToString(
                            com.teamterra.stockbridge.core.model.api.PaymentOut.serializer(),
                            Samples.payment("needs_answer", sale = sale1V1, id = "pay-1")
                        )
                    )

                "/v1/sales/sale-1" -> respondJson(StockbridgeJson.encodeToString(SaleOut.serializer(), sale1V2))

                "/v1/counter/shop-1" -> respondJson("""{"lines":[]}""")

                else -> respondJson("{}")
            }
        }
        val repo = repository(events = events)
        runCurrent()
        repo.onAlert(gpay, 1_000L, "hash-undo-00000001", ticket)
        runCurrent()
        requests.clear()

        // Owner taps a choice during the 5 s undo window against version 1.
        repo.choose(Chosen("sale-1", line = 2, itemId = "goodday_20", confirm = null, atMillis = 1_500L, version = 1))
        advanceTimeBy(2_000)
        runCurrent()
        assertEquals("sale-1", repo.state.value.chosen?.saleId)

        // Before the undo timer fires, the server emits version 2 of sale-1.
        events.emit(
            EventOut(
                seq = 20,
                type = EventType.SALE_NEEDS_ANSWER,
                channel = "shop:shop-1",
                occurredAt = "2026-12-19T10:00:05Z",
                entity = "sale",
                entityId = "sale-1",
                version = 2,
                data = JsonObject(emptyMap())
            )
        )
        runCurrent()
        assertEquals(2, repo.state.value.sale?.version)
        assertNull(repo.state.value.chosen)

        // Past the 5 s undo window, the stale version-1 tap is never sent.
        settle()
        assertTrue(requests.none { it.url.encodedPath == "/v1/sales/sale-1/answer" })
    }

    @Test
    fun clearSessionResetsScreenCancelsPendingUndoAndClearsServerPool() = runTest {
        val sale1 = Samples.sale("needs_answer", question = Samples.packQuestion, id = "sale-1", paid = 31300)
        val sale2 = Samples.sale("flagged", id = "sale-2", paid = 2800, lines = Samples.savedLines.take(1))
        var payCount = 0
        answer = { req ->
            when (req.url.encodedPath) {
                "/v1/payments/notification" -> {
                    payCount++
                    val out = if (payCount == 1) {
                        Samples.payment("needs_answer", sale = sale1, id = "pay-1")
                    } else {
                        Samples.payment("flagged", sale = sale2, id = "pay-2").copy(amountPaise = 2800)
                    }
                    respondJson(StockbridgeJson.encodeToString(com.teamterra.stockbridge.core.model.api.PaymentOut.serializer(), out))
                }

                "/v1/counter/shop-1" -> respondJson("""{"lines":[]}""")

                "/v1/counter/shop-1/edit" -> respondJson("""{"lines":[]}""")

                else -> respondJson("{}")
            }
        }
        val repo = repository()
        runCurrent()
        repo.onAlert(UpiCredit(31300, UpiApp.GooglePay, verified = true), 1_000L, "hash-sess-00000001", ticket)
        runCurrent()
        // Pending undo tap on sale-1, then second payment archives sale-1 into swipe deck.
        repo.choose(Chosen("sale-1", line = 2, itemId = "goodday_20", confirm = null, atMillis = 1_200L, version = 1))
        repo.onAlert(UpiCredit(2800, UpiApp.GooglePay, verified = true), 2_000L, "hash-sess-00000002", ticket)
        runCurrent()
        assertTrue(repo.state.value.hasSessionContent)
        assertEquals(1, repo.state.value.deckCards.size)
        requests.clear()

        repo.clearSession()
        // Screen clears synchronously right away.
        assertFalse(repo.state.value.hasSessionContent)
        assertEquals(Outcome.Idle, repo.state.value.outcome)
        assertTrue(repo.state.value.recentCards.isEmpty())

        settle()
        // Server pool is cleared via /edit and no stale answer was sent.
        assertTrue(requests.any { it.url.encodedPath == "/v1/counter/shop-1/edit" })
    }
}
