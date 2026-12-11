package com.teamterra.stockbridge.feature.requests

import com.teamterra.stockbridge.core.data.cache.CacheDao
import com.teamterra.stockbridge.core.data.cache.CacheEntry
import com.teamterra.stockbridge.core.data.outbox.Outbox
import com.teamterra.stockbridge.core.data.outbox.OutboxDao
import com.teamterra.stockbridge.core.data.outbox.OutboxEntity
import com.teamterra.stockbridge.core.data.outbox.OutboxKind
import com.teamterra.stockbridge.core.data.outbox.OutboxSender
import com.teamterra.stockbridge.core.data.outbox.OutboxState
import com.teamterra.stockbridge.core.model.api.EventOut
import com.teamterra.stockbridge.core.model.api.EventType
import com.teamterra.stockbridge.core.model.api.Locale
import com.teamterra.stockbridge.core.model.api.RequestOut
import com.teamterra.stockbridge.core.network.ApiEndpoint
import com.teamterra.stockbridge.core.network.StockbridgeJson
import com.teamterra.stockbridge.core.network.http.ApiError
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.core.testing.FakeTokenStore
import com.teamterra.stockbridge.core.testing.testSession
import com.teamterra.stockbridge.feature.requests.data.AnswerResult
import com.teamterra.stockbridge.feature.requests.data.DeclineReason
import com.teamterra.stockbridge.feature.requests.data.InboxState
import com.teamterra.stockbridge.feature.requests.data.LocalAnswerState
import com.teamterra.stockbridge.feature.requests.data.OfferKind
import com.teamterra.stockbridge.feature.requests.data.OfferRules
import com.teamterra.stockbridge.feature.requests.data.OfferStatus
import com.teamterra.stockbridge.feature.requests.data.PlanNote
import com.teamterra.stockbridge.feature.requests.data.RequestsApi
import com.teamterra.stockbridge.feature.requests.data.RequestsRepository
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RequestsRepositoryTest {
    private class Dao : OutboxDao {
        val rows = MutableStateFlow<List<OutboxEntity>>(emptyList())

        override suspend fun insert(row: OutboxEntity): Long {
            val id = rows.value.size + 1L
            rows.value = rows.value + row.copy(id = id)
            return id
        }

        override suspend fun pending(baseUrl: String, userId: String) = rows.value.filter { it.state == OutboxState.Pending }

        override suspend fun update(id: Long, state: OutboxState, attempts: Int, errorCode: String?, now: Long) {
            rows.value = rows.value.map { if (it.id == id) it.copy(state = state) else it }
        }

        override suspend fun finish(id: Long, state: OutboxState, attempts: Int, errorCode: String?, body: String, now: Long) =
            update(id, state, attempts, errorCode, now)

        override fun observe(scopeKind: String, scopeId: String, baseUrl: String, userId: String): Flow<List<OutboxEntity>> =
            rows.map { all -> all.filter { it.scopeId == scopeId && it.baseUrl == baseUrl && it.userId == userId } }

        override fun pendingCount(baseUrl: String, userId: String): Flow<Int> = rows.map { it.size }

        override suspend fun pendingFor(baseUrl: String, userId: String, path: String): OutboxEntity? =
            rows.value.firstOrNull { it.baseUrl == baseUrl && it.userId == userId && it.path == path && it.state == OutboxState.Pending }

        override suspend fun deleteRefused(id: Long) = Unit

        override suspend fun deleteSentBefore(before: Long) = Unit
    }

    private class Cache : CacheDao {
        val entries = MutableStateFlow<Map<String, CacheEntry>>(emptyMap())

        override suspend fun put(entry: CacheEntry) {
            entries.value = entries.value + (entry.key to entry)
        }

        override fun observe(key: String): Flow<CacheEntry?> = entries.map { it[key] }

        override suspend fun clear() {
            entries.value = emptyMap()
        }
    }

    private val base = "https://api.test"
    private val owner = testSession(base).copy(role = "SHOP_OWNER")
    private val tokens = FakeTokenStore(owner)
    private val dao = Dao()
    private val cache = Cache()
    private val calls = mutableListOf<HttpRequestData>()
    private var offline = false
    private val server = mutableMapOf<String, RequestOut>()

    private fun request(
        id: String,
        status: String = "pending",
        version: Int = 1,
        kind: String = "take",
        key: String = "request.take.clearance",
        params: JsonObject = takeParams()
    ) = RequestOut(
        id = id,
        proposalId = "p1",
        lotId = "lot-1",
        shopId = "shop-1",
        kind = kind,
        qty = 12,
        unitPricePaise = 1000,
        messageKey = key,
        messageParams = params,
        status = status,
        expiresAt = "2026-12-07T10:00:00Z",
        createdAt = "2026-12-06T08:00:00Z",
        version = version
    )

    private fun takeParams(extra: JsonObject.() -> JsonObject = { this }) = buildJsonObject {
        put("item", "Amul Taaza 500 ml")
        put("qty", 12)
        put("unit_price_paise", 1000)
        put("distributor_price_paise", 1700)
        put("weekly_sales", 14)
        put("expiry_on", "2026-12-10")
    }.extra()

    private fun TestScope.repository(): RequestsRepository {
        val client =
            HttpClient(
                MockEngine(
                    MockEngineConfig().apply {
                        dispatcher = StandardTestDispatcher(testScheduler)
                        addHandler { req ->
                            calls += req
                            if (offline) throw IOException("no network")
                            val path = req.url.encodedPath
                            val body =
                                when {
                                    path.endsWith("/shops/shop-1/requests") ->
                                        """{"items":${StockbridgeJson.encodeToString(
                                            kotlinx.serialization.builtins.ListSerializer(RequestOut.serializer()),
                                            server.values.filter {
                                                it.status == "pending"
                                            }
                                        )}}"""

                                    path.startsWith("/v1/requests/") -> {
                                        val r = server[path.removePrefix("/v1/requests/")]
                                        if (r == null) {
                                            return@addHandler respond(
                                                """{"type":"about:blank","title":"x","status":404,"code":"not_found"}""",
                                                HttpStatusCode.NotFound,
                                                headersOf(HttpHeaders.ContentType, "application/json")
                                            )
                                        }
                                        StockbridgeJson.encodeToString(RequestOut.serializer(), r)
                                    }

                                    else -> "{}"
                                }
                            respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
                        }
                    }
                )
            ) {
                expectSuccess = false
                install(ContentNegotiation) { json(StockbridgeJson) }
            }
        val outbox =
            Outbox(dao, OutboxSender(dao, { _, _ -> ApiResult.Failure(ApiError.Offline) }, tokens), tokens, { null }, backgroundScope)
        return RequestsRepository(
            RequestsApi(
                client,
                ApiEndpoint {
                    base
                }
            ),
            tokens,
            outbox,
            cache,
            backgroundScope,
            { Locale.EN },
            { testScheduler.currentTime }
        )
    }

    private fun event(type: EventType, id: String, version: Int, status: String, extra: JsonObject.() -> JsonObject = { this }) = EventOut(
        seq = version,
        type = type,
        channel = "shop:shop-1",
        occurredAt = "2026-12-06T09:00:00Z",
        entity = "request",
        entityId = id,
        version = version,
        data =
            buildJsonObject {
                put("request_id", id)
                put("shop_id", "shop-1")
                put("status", status)
                put("version", version)
            }.extra()
    )

    private suspend fun RequestsRepository.state(): InboxState = inbox.first()

    @Test
    fun theWaitingOffersLoadAndAreCachedForTheNextStart() = runTest {
        server["r1"] = request("r1")
        val repo = repository()
        runCurrent()
        val s = repo.state()
        assertEquals(setOf("r1"), s.offers.keys)
        assertEquals(1, s.waiting.size)
        assertTrue(cache.entries.value.keys.single().startsWith("requests:$base:user-1:shop-1"))
    }

    @Test
    fun anAnswerIsSavedInTheOutboxOnceWithItsOwnKey() = runTest {
        server["r1"] = request("r1")
        val repo = repository()
        runCurrent()
        val offer = repo.state().offers.getValue("r1")
        assertEquals(AnswerResult.Saved, repo.answer(owner, offer, 8))
        // A second tap (or the notification action) finds the saved answer and adds nothing.
        assertEquals(AnswerResult.AlreadySaved, repo.answer(owner, offer, 12))
        val row = dao.rows.value.single()
        assertEquals(OutboxKind.Answer, row.kind)
        assertEquals("/v1/requests/r1/answer", row.path)
        assertTrue(row.bodyJson.contains("\"accepted_qty\":8"))
        assertTrue(row.idempotencyKey.isNotBlank())
        runCurrent()
        assertEquals(8, repo.state().local.getValue("r1").acceptedQty)
    }

    @Test
    fun offlineTheAnswerWaitsInTheOutboxAndShowsAsSending() = runTest {
        server["r1"] = request("r1")
        val repo = repository()
        runCurrent()
        offline = true
        val offer = repo.state().offers.getValue("r1")
        assertEquals(AnswerResult.Saved, repo.answer(owner, offer, 0, DeclineReason.NoSpace))
        runCurrent()
        val row = dao.rows.value.single()
        assertEquals(OutboxState.Pending, row.state)
        assertTrue(row.bodyJson.contains("\"reason\":\"no_space\""))
        assertEquals(LocalAnswerState.Sending, repo.state().local.getValue("r1").state)
    }

    @Test
    fun aReasonIsOnlySentWithADecline() = runTest {
        server["r1"] = request("r1")
        val repo = repository()
        runCurrent()
        repo.answer(owner, repo.state().offers.getValue("r1"), 5, DeclineReason.Price)
        assertFalse(dao.rows.value.single().bodyJson.contains("price"))
    }

    @Test
    fun anAnswerStillQueuedShowsAfterARestart() = runTest {
        server["r1"] = request("r1")
        val first = repository()
        runCurrent()
        offline = true
        first.answer(owner, first.state().offers.getValue("r1"), 0, DeclineReason.HaveEnough)
        // The app is closed and opened again, still offline: the same outbox, a new repository.
        val again = repository()
        runCurrent()
        val local = again.state().local.getValue("r1")
        assertEquals(0, local.acceptedQty)
        assertEquals(DeclineReason.HaveEnough, local.reason)
        assertEquals(LocalAnswerState.Sending, local.state)
        assertTrue(again.state().waiting.isEmpty())
        assertEquals(AnswerResult.AlreadySaved, again.answer(owner, again.state().offers.getValue("r1"), 12))
    }

    @Test
    fun aHelperOrAnotherShopCannotAnswer() = runTest {
        server["r1"] = request("r1")
        val repo = repository()
        runCurrent()
        val offer = repo.state().offers.getValue("r1")
        assertEquals(AnswerResult.Refused, repo.answer(owner.copy(role = "HELPER"), offer, 12))
        assertEquals(AnswerResult.Refused, repo.answer(owner.copy(shopIds = listOf("shop-2")), offer, 12))
        assertTrue(dao.rows.value.isEmpty())
    }

    @Test
    fun aWithdrawnOfferCannotBeAnsweredAndLeavesANote() = runTest {
        server["r1"] = request("r1")
        val repo = repository()
        runCurrent()
        val closed = mutableListOf<String>()
        backgroundScope.launch { repo.closed.collect { closed += it } }
        runCurrent()
        val offer = repo.state().offers.getValue("r1")
        repo.apply(
            event(EventType.REQUEST_UPDATED, "r1", 2, "cancelled") {
                JsonObject(this + ("cancel_reason" to JsonPrimitive("replanned")))
            }
        )
        runCurrent()
        val s = repo.state()
        assertEquals(OfferStatus.Withdrawn, s.offers.getValue("r1").status)
        assertEquals(PlanNote.Kind.Withdrawn, s.note?.kind)
        assertEquals(listOf("r1"), closed)
        assertEquals(AnswerResult.Closed, repo.answer(owner, offer, 12))
    }

    @Test
    fun anOfferCutDownSinceItWasShownIsNotAnswered() = runTest {
        server["r1"] = request("r1")
        val repo = repository()
        runCurrent()
        val shown = repo.state().offers.getValue("r1")
        repo.apply(event(EventType.REQUEST_UPDATED, "r1", 2, "pending") { JsonObject(this + ("qty" to JsonPrimitive(4))) })
        runCurrent()
        assertEquals(AnswerResult.Closed, repo.answer(owner, shown, 12))
        assertTrue(dao.rows.value.isEmpty())
    }

    @Test
    fun anOlderEventNeverRollsAnOfferBack() = runTest {
        server["r1"] = request("r1", status = "accepted", version = 3).copy(acceptedQty = 12)
        val repo = repository()
        runCurrent()
        repo.offer("r1")
        repo.apply(event(EventType.REQUEST_UPDATED, "r1", 2, "pending"))
        runCurrent()
        assertEquals(OfferStatus.Accepted, repo.state().offers.getValue("r1").status)
    }

    @Test
    fun aNewOfferOnTheStreamIsReadFromTheServer() = runTest {
        val repo = repository()
        runCurrent()
        server["r2"] = request("r2")
        repo.apply(event(EventType.REQUEST_CREATED, "r2", 1, "pending"))
        runCurrent()
        assertEquals(setOf("r2"), repo.state().offers.keys)
        assertTrue(calls.any { it.url.encodedPath == "/v1/requests/r2" })
    }

    @Test
    fun anotherShopsEventIsIgnored() = runTest {
        val repo = repository()
        runCurrent()
        repo.apply(event(EventType.REQUEST_CREATED, "r9", 1, "pending") { JsonObject(this + ("shop_id" to JsonPrimitive("shop-2"))) })
        runCurrent()
        assertTrue(repo.state().offers.isEmpty())
    }

    @Test
    fun aResyncDropsAnswersTheServerNoLongerHas() = runTest {
        // A demo reset: the answered offer is gone on the server. A plain refresh keeps it under "Answered just now";
        // a resync (the stream's snapshot) follows the server.
        server["r1"] = request("r1")
        val repo = repository()
        runCurrent()
        repo.answer(owner, repo.state().offers.getValue("r1"), 12)
        dao.rows.value = dao.rows.value.map { it.copy(state = OutboxState.Sent) }
        server["r1"] = request("r1", status = "accepted", version = 2).copy(acceptedQty = 12)
        repo.refresh()
        runCurrent()
        assertTrue("r1" in repo.state().local)
        server.clear()
        repo.load(com.teamterra.stockbridge.core.network.realtime.StreamTarget.Shop("shop-1"), 0)
        runCurrent()
        assertTrue(repo.state().offers.isEmpty())
        assertTrue(repo.state().local.isEmpty())
    }

    @Test
    fun aResyncKeepsAnAnswerStillWaitingToBeSent() = runTest {
        server["r1"] = request("r1")
        val repo = repository()
        runCurrent()
        offline = true
        repo.answer(owner, repo.state().offers.getValue("r1"), 12)
        offline = false
        server.clear()
        repo.load(com.teamterra.stockbridge.core.network.realtime.StreamTarget.Shop("shop-1"), 0)
        runCurrent()
        assertEquals(12, repo.state().local.getValue("r1").acceptedQty)
    }

    @Test
    fun aReceiverNeverHoldsTheGiversNumbers() {
        // Whatever extra the server sends, a take offer reads only its own whitelisted params.
        val leaky =
            request(
                "r1",
                params =
                    takeParams {
                        JsonObject(
                            this +
                                mapOf(
                                    "giver_shop" to JsonPrimitive("Sri Lakshmi Stores"),
                                    "giver_weekly_sales" to JsonPrimitive(2),
                                    "credit_paise" to JsonPrimitive(216000)
                                )
                        )
                    }
            )
        val offer = OfferRules.fromRequest(leaky)
        assertEquals(OfferKind.TakeClearance, offer.kind)
        assertNull(offer.creditPaise)
        assertEquals(14, offer.weeklySales)
        assertFalse(offer.toString().contains("Lakshmi"))
    }

    @Test
    fun theMoneyFollowsTheCount() {
        val take = OfferRules.fromRequest(request("r1"))
        assertEquals(12_000L, take.moneyFor(12))
        assertEquals(4_000L, take.moneyFor(4))
        assertEquals(1_700L, take.distributorPricePaise)
        val ret =
            OfferRules.fromRequest(
                request(
                    "r2",
                    kind = "give",
                    key = "request.give.take_back",
                    params =
                        buildJsonObject {
                            put("item", "Amul Taaza 500 ml")
                            put("credit_paise", 216000)
                        }
                )
            )
        assertEquals(OfferKind.Return, ret.kind)
        assertEquals(216_000L, ret.moneyFor(12))
        assertEquals(108_000L, ret.moneyFor(6))
    }

    @Test
    fun aReceiverSeesHowManyItSellsBeforeExpiry() {
        val offer = OfferRules.fromRequest(request("r1"))
        // 14 a week, 4 days to 10 Dec: 8.
        assertEquals(8, offer.sellsBeforeExpiry(java.time.LocalDate.parse("2026-12-06")))
    }

    private fun rescheduleParams() = buildJsonObject {
        put("item", "Amul Taaza 500 ml")
        put("item_id", "amul_taaza_500ml")
        put("qty", 12)
        put("from_on", "2026-12-07")
        put("van_on", "2026-12-09")
        // Stray fields a reschedule question must never show.
        put("weekly_sales", 14)
        put("credit_paise", 216000)
        put("giver_name", "Lakshmi Stores")
    }

    @Test
    fun aRescheduleQuestionReadsAsANewVanDayWithNoMoney() {
        val offer = OfferRules.fromRequest(request("r9", kind = "reschedule", key = "request.reschedule", params = rescheduleParams()))
        assertEquals(OfferKind.Reschedule, offer.kind)
        assertFalse(offer.kind.isOffer)
        assertEquals(java.time.LocalDate.parse("2026-12-07"), offer.fromOn)
        assertEquals(java.time.LocalDate.parse("2026-12-09"), offer.vanOn)
        assertEquals(0L, offer.moneyFor(12))
        assertNull(offer.weeklySales)
        assertNull(offer.creditPaise)
        assertFalse(offer.toString().contains("Lakshmi"))
    }

    @Test
    fun aRescheduleIsAnsweredYesOrNoNeverInBetween() = runTest {
        server["r9"] = request("r9", kind = "reschedule", key = "request.reschedule", params = rescheduleParams())
        val repo = repository()
        runCurrent()
        val offer = repo.state().offers.getValue("r9")
        assertEquals(AnswerResult.Refused, repo.answer(owner, offer, 5))
        assertTrue(dao.rows.value.isEmpty())
        assertEquals(AnswerResult.Saved, repo.answer(owner, offer, 12))
        assertTrue(dao.rows.value.single().bodyJson.contains("\"accepted_qty\":12"))
    }

    @Test
    fun anOfferPastItsDeadlineIsNotAnswered() = runTest {
        server["r1"] = request("r1")
        val repo = repository()
        runCurrent()
        val offer = repo.state().offers.getValue("r1").copy(expiresAt = java.time.Instant.EPOCH) // the test clock starts at 0
        assertTrue(offer.pastDeadline())
        assertEquals(AnswerResult.Closed, repo.answer(owner, offer, 12))
        assertTrue(dao.rows.value.isEmpty())
    }
}
