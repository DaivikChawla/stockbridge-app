package com.teamterra.stockbridge.feature.stock

import com.teamterra.stockbridge.core.data.cache.CacheDao
import com.teamterra.stockbridge.core.data.cache.CacheEntry
import com.teamterra.stockbridge.core.data.outbox.Outbox
import com.teamterra.stockbridge.core.data.outbox.OutboxDao
import com.teamterra.stockbridge.core.data.outbox.OutboxEntity
import com.teamterra.stockbridge.core.data.outbox.OutboxKind
import com.teamterra.stockbridge.core.data.outbox.OutboxSender
import com.teamterra.stockbridge.core.data.outbox.OutboxState
import com.teamterra.stockbridge.core.designsystem.component.Fate
import com.teamterra.stockbridge.core.model.api.Problem
import com.teamterra.stockbridge.core.model.api.ShopStockOut
import com.teamterra.stockbridge.core.model.api.StockCountCreate
import com.teamterra.stockbridge.core.model.api.StockItemOut
import com.teamterra.stockbridge.core.model.api.StockLotOut
import com.teamterra.stockbridge.core.network.ApiEndpoint
import com.teamterra.stockbridge.core.network.StockbridgeJson
import com.teamterra.stockbridge.core.network.http.ApiError
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.core.testing.FakeTokenStore
import com.teamterra.stockbridge.core.testing.testSession
import com.teamterra.stockbridge.feature.stock.R
import com.teamterra.stockbridge.feature.stock.alert.ExpiryAlerts
import com.teamterra.stockbridge.feature.stock.data.CountResult
import com.teamterra.stockbridge.feature.stock.data.Doing
import com.teamterra.stockbridge.feature.stock.data.StockApi
import com.teamterra.stockbridge.feature.stock.data.StockFilter
import com.teamterra.stockbridge.feature.stock.data.StockLoad
import com.teamterra.stockbridge.feature.stock.data.StockRepository
import com.teamterra.stockbridge.feature.stock.data.StockRules
import com.teamterra.stockbridge.feature.stock.data.StockState
import com.teamterra.stockbridge.feature.stock.ui.CheckUi
import com.teamterra.stockbridge.feature.stock.ui.offerErrorText
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.ZonedDateTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private fun lot(id: String, days: Int, qty: Int, fate: String?) = StockLotOut(
    lotId = id,
    batchCode = "B-$id",
    expiryOn = "2026-12-20",
    daysToExpiry = days,
    qty = qty,
    reservedQty = 0,
    version = 1,
    stockChangedAt = "2026-12-04T10:00:00Z",
    fate = fate
)

private fun item(
    id: String,
    fate: String?,
    lots: List<StockLotOut>,
    low: Boolean = false,
    onShelf: Int = lots.sumOf { it.qty },
    request: String? = null,
    claim: String? = null,
    cover: Double? = null
) = StockItemOut(
    itemId = id,
    name = id,
    pack = "1",
    mrpPaise = 1000,
    onShelf = onShelf,
    fate = fate,
    runningLow = low,
    waitingRequestId = request,
    waitingRequestKind = request?.let { "give" },
    claimDocumentId = claim,
    daysOfCover = cover,
    lots = lots
)

class StockRulesTest {
    @Test
    fun aNewOfferUsesTheServerCutoffEvenWhenTheBatchHasNoFate() {
        val stock = ShopStockOut("shop-1", "2026-12-04", true, 2, emptyList(), offerMinDays = 12)
        assertFalse(StockRules.canOffer(lot("a", 11, 6, null), stock))
        assertTrue(StockRules.canOffer(lot("a", 12, 6, null), stock))
        assertFalse(StockRules.canOffer(lot("a", 12, 6, null).copy(reservedQty = 6), stock))
        assertFalse(StockRules.canOffer(lot("a", 8, 6, null), stock.copy(offerMinDays = null)))
    }

    @Test
    fun aRejectedOfferReportsTheClaimWindowWithoutSuggestingANetworkRetry() {
        val error = ApiError.Http(422, Problem(title = "Too close to expiry", status = 422, code = "too_close_to_expiry"))
        assertEquals(R.string.stock_offer_too_close, offerErrorText(error))
        assertEquals(R.string.stock_offer_failed, offerErrorText(ApiError.Offline))
    }

    @Test
    fun ownerMatchesTheStoredRoleName() {
        // The session stores the role enum's name (SHOP_OWNER); the wire value (shop_owner) also counts.
        assertTrue(StockState(role = "SHOP_OWNER").isOwner)
        assertTrue(StockState(role = "shop_owner").isOwner)
        assertFalse(StockState(role = "HELPER").isOwner)
    }

    private val bread = item("bread", "cutting_close", listOf(lot("b1", 2, 6, "cutting_close")), low = true)
    private val horlicks =
        item("horlicks", "will_expire", listOf(lot("h1", 27, 14, "will_expire"), lot("h2", 60, 4, "sells_in_time")), request = "r1")
    private val curd = item("curd", "claim", listOf(lot("c1", 1, 5, "claim")), claim = "d1")
    private val parle = item("parle", "sells_in_time", listOf(lot("p1", 60, 24, "sells_in_time")))
    private val goodday = item("goodday", null, emptyList(), low = true, onShelf = 0)
    private val all = listOf(curd, horlicks, bread, goodday, parle)

    @Test
    fun aTypedCountStaysWithItsBatch() {
        fun shelf(vararg lots: StockLotOut) =
            StockState(stock = ShopStockOut("shop-1", "2026-12-04", true, 2, listOf(item("maggi", null, lots.toList()))))
        val typed = CheckUi(state = shelf(lot("a", 3, 10, null), lot("b", 5, 7, null)), selected = "a", counted = 4, countedFor = "a")
        assertEquals(4, typed.shown)
        // Batch a sold out and left the shelf: b shows what the app expects for b, not the 4 typed for a.
        val reloaded = typed.copy(state = shelf(lot("b", 5, 7, null)))
        assertEquals("b", reloaded.current?.lot?.lotId)
        assertEquals(7, reloaded.shown)
    }

    @Test
    fun filtersKeepTheServersOrder() {
        assertEquals(all, StockRules.filter(all, StockFilter.All))
        assertEquals(listOf(curd, horlicks, bread), StockRules.filter(all, StockFilter.Expiring))
        assertEquals(listOf(bread, goodday), StockRules.filter(all, StockFilter.Low))
    }

    @Test
    fun theKeyLotIsTheWorstFateThenTheSoonest() {
        assertEquals("h1", StockRules.keyLot(horlicks)?.lotId)
        assertEquals(Fate.Claim, StockRules.fateOf("claim"))
        assertNull(StockRules.fateOf(null))
    }

    @Test
    fun whatStockbridgeIsDoing() {
        assertEquals(Doing.Offer("r1", take = false), StockRules.doing(horlicks))
        assertEquals(Doing.Claim("d1"), StockRules.doing(curd))
        assertEquals(Doing.Nothing, StockRules.doing(parle))
        assertEquals(Doing.Watching, StockRules.doing(horlicks.copy(waitingRequestId = null)))
        assertEquals(horlicks, StockRules.needsYou(all))
    }

    @Test
    fun theDailyAlertTakesOnlyWhatExpiresHereWithinAWeek() {
        // Horlicks expires in 27 days: not this week. Curd needs a claim tomorrow. Bread is only cutting close.
        assertEquals(listOf(curd), StockRules.alertItems(all))
        val soon = horlicks.copy(lots = listOf(lot("h1", 5, 14, "will_expire")))
        assertEquals(listOf(soon), StockRules.alertItems(listOf(soon, bread, parle)))
        // No sales yet (no fate): the date alone still alerts within the week, never later (task 24b).
        val fresh = horlicks.copy(lots = listOf(lot("h2", 3, 5, null)))
        val later = horlicks.copy(lots = listOf(lot("h3", 20, 5, null)))
        assertEquals(listOf(fresh), StockRules.alertItems(listOf(fresh, later)))
    }

    @Test
    fun coverAndDifference() {
        assertEquals(3, StockRules.coverDays(parle.copy(daysOfCover = 3.9)))
        assertEquals(1f, StockRules.coverFraction(parle.copy(daysOfCover = 40.0)))
        assertEquals(-2, StockRules.difference(12, 14))
    }

    @Test
    fun theAlertRunsAtNineShopTime() {
        val eight = ZonedDateTime.parse("2026-12-07T08:00:00+05:30[Asia/Kolkata]")
        assertEquals(Duration.ofHours(1), ExpiryAlerts.delayToNextRun(eight))
        val ten = ZonedDateTime.parse("2026-12-07T10:00:00+05:30[Asia/Kolkata]")
        assertEquals(Duration.ofHours(23), ExpiryAlerts.delayToNextRun(ten))
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class StockRepositoryTest {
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
            rows.map { all -> all.filter { it.scopeId == scopeId } }

        override fun pendingCount(baseUrl: String, userId: String): Flow<Int> = rows.map { it.size }

        override suspend fun pendingFor(baseUrl: String, userId: String, path: String): OutboxEntity? = rows.value.firstOrNull {
            it.path ==
                path
        }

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
    private val tokens = FakeTokenStore(testSession(base))
    private val dao = Dao()
    private val cache = Cache()
    private val calls = mutableListOf<HttpRequestData>()
    private var offline = false
    private var countStatus = "applied"

    /** When set, the first shelf read waits for it and answers with the owner's shelf (rates and fates). */
    private var ownerGate: CompletableDeferred<Unit>? = null
    private var ownerTaken = false
    private val ownerShelf get() = shelf.copy(items = shelf.items.map { it.copy(perDay = 2.0, sold30d = 60) })
    private val shelf =
        ShopStockOut(
            shopId = "shop-1",
            today = "2026-12-04",
            synthetic = true,
            leadDays = 2,
            items = listOf(item("horlicks", "will_expire", listOf(lot("h1", 27, 14, "will_expire"))))
        )

    private fun TestScope.repository(): StockRepository {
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
                                    path == "/v1/shops/shop-1/stock" && ownerGate != null && !ownerTaken -> {
                                        ownerTaken = true
                                        ownerGate?.await()
                                        StockbridgeJson.encodeToString(ShopStockOut.serializer(), ownerShelf)
                                    }

                                    path == "/v1/shops/shop-1/stock" -> StockbridgeJson.encodeToString(ShopStockOut.serializer(), shelf)

                                    path == "/v1/stock-counts" && req.method == HttpMethod.Post ->
                                        """{"id":"c1","shop_id":"shop-1","lot_id":"h1","counted_qty":12,"system_qty":14,
                                            "observed_at":"2026-12-04T10:00:00Z","status":"$countStatus","counted_by_user_id":"user-1",
                                            "created_at":"2026-12-04T10:00:01Z"}"""

                                    else -> """{"items":[],"next_cursor":null}"""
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
        return StockRepository(StockApi(client, ApiEndpoint { base }), tokens, outbox, cache, backgroundScope) { testScheduler.currentTime }
    }

    @Test
    fun theAlertLinksFilterIsSharedByEveryStockScreen() = runTest {
        val repo = repository()
        assertEquals(StockFilter.All, repo.filter.value)
        repo.setFilter(StockFilter.Expiring)
        // A Stock screen made after the link (or one already showing) reads the same value; nothing consumes it.
        assertEquals(StockFilter.Expiring, repo.filter.value)
    }

    @Test
    fun anOwnersLateReadNeverLandsInTheHelpersView() = runTest {
        val repo = repository()
        runCurrent()
        val gate = CompletableDeferred<Unit>()
        ownerGate = gate
        // The owner's refresh is in flight when the owner signs out and a café helper signs in to the same shop.
        val late = backgroundScope.async { repo.refresh() }
        runCurrent()
        tokens.save(testSession(base, userId = "helper-1").copy(token = "helper-token", role = "HELPER", shopIds = listOf("shop-1")))
        runCurrent()
        gate.complete(Unit)
        runCurrent()
        assertFalse("the owner's answer is dropped", late.await())
        val s = repo.state.value
        assertEquals("HELPER", s.role)
        assertEquals(shelf, s.stock)
        assertTrue(cache.entries.value.keys.none { it.contains(":helper-1:") && cache.entries.value[it]!!.json.contains("sold_30d\":60") })
    }

    /** Task 24: the same owner signing in again (a new login id, same token text) is another login for a late read. */
    @Test
    fun aLateReadNeverLandsInTheNextLoginOfTheSameOwner() = runTest {
        tokens.save(testSession(base).copy(sessionId = "login-1"))
        val repo = repository()
        runCurrent()
        val gate = CompletableDeferred<Unit>()
        ownerGate = gate
        val late = backgroundScope.async { repo.refresh() }
        runCurrent()
        tokens.save(testSession(base).copy(sessionId = "login-2"))
        runCurrent()
        gate.complete(Unit)
        runCurrent()
        assertFalse("the first login's answer is dropped", late.await())
        assertEquals("login-2", repo.state.value.login)
    }

    @Test
    fun loadsTheShelfAndKeepsACopyForTheNextStart() = runTest {
        val repo = repository()
        runCurrent()
        val s = repo.state.value
        assertEquals(StockLoad.Ready, s.load)
        assertEquals("horlicks", s.stock?.items?.single()?.itemId)
        assertTrue(cache.entries.value.keys.single().startsWith("stock:$base:user-1:shop-1"))
    }

    @Test
    fun aSavedShelfFromAnEarlierDemoIsReplacedByTheServersOnTheNextRead() = runTest {
        // A phone that kept last week's 18-item shelf (app reinstalled with install -r, or a reset it missed) must show
        // the server's shelf as soon as it is read, and save that one for the next start.
        val old = shelf.copy(items = listOf(item("old_item", null, listOf(lot("o1", 90, 5, null)))))
        val key = "stock:$base:user-1:shop-1"
        cache.put(CacheEntry(key, StockbridgeJson.encodeToString(ShopStockOut.serializer(), old), null, 1L))
        val repo = repository()
        runCurrent()
        assertEquals(shelf, repo.state.value.stock)
        assertTrue(cache.entries.value[key]!!.json.contains("horlicks"))
        repo.refresh()
        assertEquals(shelf, repo.state.value.stock)
        assertFalse(repo.state.value.stale)
    }

    @Test
    fun aFailedReadKeepsTheSavedCopyMarkedAsSuch() = runTest {
        val repo = repository()
        runCurrent()
        offline = true
        repo.refresh()
        val s = repo.state.value
        assertEquals(StockLoad.Ready, s.load)
        assertTrue(s.stale)
        assertEquals(shelf, s.stock)
    }

    @Test
    fun aCountPostsAndSaysWhetherItWasApplied() = runTest {
        val repo = repository()
        runCurrent()
        assertTrue(repo.count("h1", 12) is CountResult.Applied)
        countStatus = "flagged"
        assertTrue(repo.count("h1", 12) is CountResult.Flagged)
        val posts = calls.filter { it.method == HttpMethod.Post }
        assertEquals(2, posts.size)
        // Each count has its own key, so two counts are two counts; a retry of one keeps its key.
        assertEquals(2, posts.map { it.headers["Idempotency-Key"] }.toSet().size)
    }

    @Test
    fun noNetworkSavesTheCountWithItsTimeAndKey() = runTest {
        val repo = repository()
        runCurrent()
        offline = true
        val at = Instant.parse("2026-12-04T09:30:00Z")
        assertEquals(CountResult.Saved, repo.count("h1", 12, at))
        val row = dao.rows.value.single()
        assertEquals(OutboxKind.StockCount, row.kind)
        assertEquals("/v1/stock-counts", row.path)
        val body = StockbridgeJson.decodeFromString(StockCountCreate.serializer(), row.bodyJson)
        assertEquals(12, body.countedQty)
        assertEquals(at.toString(), body.observedAt)
        val sent = calls.last { it.method == HttpMethod.Post }
        assertEquals(sent.headers["Idempotency-Key"], row.idempotencyKey)
        assertTrue(sent.body is OutgoingContent)
    }
}
