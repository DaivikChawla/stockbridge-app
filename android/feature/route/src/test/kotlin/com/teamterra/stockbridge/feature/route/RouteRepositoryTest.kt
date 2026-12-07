package com.teamterra.stockbridge.feature.route

import com.teamterra.stockbridge.core.data.cache.CacheDao
import com.teamterra.stockbridge.core.data.cache.CacheEntry
import com.teamterra.stockbridge.core.model.api.DeliveryPlanOut
import com.teamterra.stockbridge.core.model.api.EventOut
import com.teamterra.stockbridge.core.model.api.EventType
import com.teamterra.stockbridge.core.network.ApiEndpoint
import com.teamterra.stockbridge.core.network.StockbridgeJson
import com.teamterra.stockbridge.core.network.realtime.StreamTarget
import com.teamterra.stockbridge.core.testing.FakeTokenStore
import com.teamterra.stockbridge.core.testing.testSession
import com.teamterra.stockbridge.feature.route.data.RouteAccess
import com.teamterra.stockbridge.feature.route.data.RouteApi
import com.teamterra.stockbridge.feature.route.data.RouteFreshness
import com.teamterra.stockbridge.feature.route.data.RouteLoad
import com.teamterra.stockbridge.feature.route.data.RouteRepository
import com.teamterra.stockbridge.feature.route.data.RouteState
import com.teamterra.stockbridge.feature.route.data.StopChange
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

private const val SETTLE_MS = 300L

@OptIn(ExperimentalCoroutinesApi::class)
class RouteRepositoryTest {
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
    private val driver = testSession(
        base,
        userId = "imran"
    ).copy(role = "DELIVERY_PARTNER", shopIds = emptyList(), routeIds = listOf("route-1"))
    private val tokens = FakeTokenStore(driver)
    private val cache = Cache()

    /** What the server answers next: a plan, a status code, or a gate that holds the answer until released. */
    private val answers = ArrayDeque<suspend () -> Pair<HttpStatusCode, String>>()
    var calls = 0

    private fun respondPlan(plan: DeliveryPlanOut) = answers.addLast {
        HttpStatusCode.OK to
            StockbridgeJson.encodeToString(DeliveryPlanOut.serializer(), plan)
    }

    private fun respondStatus(code: HttpStatusCode) = answers.addLast {
        code to
            """{"type":"about:blank","title":"x","status":${code.value},"code":"not_found"}"""
    }

    private fun api(): RouteApi {
        val engine =
            MockEngine { request ->
                calls++
                assertEquals("/v1/routes/route-1/delivery-plan", request.url.encodedPath)
                val next = answers.removeFirstOrNull() ?: { HttpStatusCode.ServiceUnavailable to "" }
                val (status, body) = next()
                respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
            }
        val client = HttpClient(engine) { install(ContentNegotiation) { json(StockbridgeJson) } }
        return RouteApi(client, ApiEndpoint { base })
    }

    private fun TestScope.repo(): RouteRepository = RouteRepository(api(), tokens, cache, backgroundScope, clock = { 1_000L })

    private suspend fun RouteRepository.now(): RouteState = state.first()

    private fun event(type: EventType) = EventOut(
        seq = 1,
        type = type,
        channel = "delivery:route-1",
        occurredAt = "2026-12-11T10:00:00Z",
        entity = "route_plan",
        entityId = "plan",
        version = 1,
        data = JsonObject(emptyMap())
    )

    @Test
    fun startsFromTheSavedPlanThenTheServer() = runTest(UnconfinedTestDispatcher()) {
        val saved = Plans.plan(1)
        cache.put(CacheEntry("route:$base:imran:route-1", StockbridgeJson.encodeToString(DeliveryPlanOut.serializer(), saved), null, 500L))
        val gate = CompletableDeferred<Unit>()
        answers.addLast {
            gate.await()
            HttpStatusCode.OK to StockbridgeJson.encodeToString(DeliveryPlanOut.serializer(), Plans.plan(2))
        }
        val repo = repo()
        runCurrent()
        val first = repo.now()
        assertEquals(1, first.plan?.version)
        assertTrue(first.fromCache)
        assertEquals(500L, first.savedAt)
        gate.complete(Unit)
        val after = repo.state.first { it.plan?.version == 2 }
        assertEquals(2, after.plan?.version)
        assertFalse(after.fromCache)
        // Not a change the driver saw happen: the cached plan may be hours old.
        assertNull(after.newVersion)
        assertTrue(after.changes.isEmpty())
    }

    @Test
    fun noPlanYetIsReadyAndEmptyAndTheSnapshotDoesNotFail() = runTest(UnconfinedTestDispatcher()) {
        respondStatus(HttpStatusCode.NotFound)
        val repo = repo()
        val s = repo.state.first { it.load != RouteLoad.Loading }
        assertEquals(RouteLoad.Ready, s.load)
        assertNull(s.plan)
        respondStatus(HttpStatusCode.NotFound)
        repo.load(StreamTarget.Route("route-1"), 7) // must not throw: an empty day is a valid snapshot
    }

    @Test
    fun aFailedSnapshotThrowsSoTheStreamRetriesAndKeepsTheHeldDay() = runTest(UnconfinedTestDispatcher()) {
        respondPlan(Plans.plan(1))
        val repo = repo()
        repo.state.first { it.plan != null }
        respondStatus(HttpStatusCode.InternalServerError)
        try {
            repo.load(StreamTarget.Route("route-1"), 9)
            fail("expected the snapshot to fail")
        } catch (_: IOException) {
            // the stream keeps its cursor and retries
        }
        assertEquals(1, repo.now().plan?.version)
        assertEquals(RouteLoad.Ready, repo.now().load)
    }

    @Test
    fun aLiveEventWhoseReadFailsThrowsSoTheStreamReplaysIt() = runTest(UnconfinedTestDispatcher()) {
        respondPlan(Plans.plan(1))
        val repo = repo()
        repo.state.first { it.plan != null }
        respondStatus(HttpStatusCode.ServiceUnavailable)
        try {
            repo.apply(event(EventType.ROUTE_UPDATED))
            fail("expected the event to fail so its cursor does not move")
        } catch (_: IOException) {
            // the stream reconnects from the old cursor and this event comes again
        }
        assertEquals(1, repo.now().plan?.version)
        respondPlan(Plans.plan(2))
        repo.apply(event(EventType.ROUTE_UPDATED))
        assertEquals(2, repo.state.first { it.plan?.version == 2 }.plan?.version)
    }

    @Test
    fun aRouteUpdateMarksTheDayOutOfDateUntilTheNewOneIsRead() = runTest(UnconfinedTestDispatcher()) {
        respondPlan(Plans.plan(1))
        val repo = repo()
        repo.state.first { it.plan != null }
        assertTrue(repo.now().actionable)
        // The read fails: the old day stays on screen but is out of date, and route actions are held.
        respondStatus(HttpStatusCode.ServiceUnavailable)
        try {
            repo.apply(event(EventType.ROUTE_UPDATED))
            fail("expected the failed read to throw")
        } catch (_: IOException) {
            // replayed by the stream
        }
        assertEquals(RouteFreshness.OutOfDate, repo.now().freshness)
        assertFalse(repo.now().actionable)
        assertEquals(1, repo.now().plan?.version)
        // A retry that fails again keeps it out of date; one that lands makes the day current again.
        respondStatus(HttpStatusCode.ServiceUnavailable)
        assertFalse(repo.refresh())
        assertEquals(RouteFreshness.OutOfDate, repo.now().freshness)
        respondPlan(Plans.plan(2))
        assertTrue(repo.refresh())
        val now = repo.state.first { it.plan?.version == 2 }
        assertEquals(RouteFreshness.Fresh, now.freshness)
        assertTrue(now.actionable)
    }

    @Test
    fun aLiveRouteUpdateReadsThePlanAgainAndMarksWhatChanged() = runTest(UnconfinedTestDispatcher()) {
        respondPlan(Plans.plan(1))
        val repo = repo()
        repo.state.first { it.plan != null }
        val v2 =
            Plans.plan(
                2,
                stops = Plans.default().map {
                    if (it.shopId ==
                        "sharma"
                    ) {
                        it.copy(id = "new", items = it.items.map { i -> i.copy(qty = 13) })
                    } else {
                        it
                    }
                }
            )
        respondPlan(v2)
        repo.apply(event(EventType.ROUTE_UPDATED))
        val s = repo.now()
        assertEquals(2, s.plan?.version)
        assertEquals(2, s.newVersion)
        assertEquals(StopChange.Count(9), s.changes["sharma:pick_up"])
        assertEquals(1, s.day?.changedCount)
        repo.changeSeen()
        assertNull(repo.now().newVersion)
        assertEquals(StopChange.Count(9), repo.now().changes["sharma:pick_up"])
        // Other events do not read the plan.
        val before = calls
        repo.apply(event(EventType.SALE_SAVED))
        assertEquals(before, calls)
        // A stop confirmed within the same version is still read (versions do not gate events).
        respondPlan(v2.copy(stops = v2.stops.map { if (it.shopId == "sharma") it.copy(status = "done") else it }))
        repo.apply(event(EventType.STOP_CONFIRMED))
        assertEquals("done", repo.now().plan?.stops?.first()?.status)
        assertNull(repo.now().changes["sharma:pick_up"])
    }

    @Test
    fun aNoPlanFromBeforeTheRouteUpdateNeverClearsTheDay() = runTest(UnconfinedTestDispatcher()) {
        respondPlan(Plans.plan(1))
        val repo = repo()
        repo.state.first { it.plan != null }
        val gate = CompletableDeferred<Unit>()
        val asked = CompletableDeferred<Unit>()
        answers.addLast {
            asked.complete(Unit)
            gate.await()
            HttpStatusCode.NotFound to """{"type":"about:blank","title":"x","status":404,"code":"not_found"}"""
        }
        val early = launch { repo.refresh() }
        asked.await()
        // The route is replaced, and the read after it fails.
        respondStatus(HttpStatusCode.ServiceUnavailable)
        try {
            repo.apply(event(EventType.ROUTE_UPDATED))
            fail("expected the failed read to throw")
        } catch (_: IOException) {
            // replayed by the stream
        }
        gate.complete(Unit)
        early.join()
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { kotlinx.coroutines.delay(SETTLE_MS) }
        // The early "no plan" was dropped: the old day stays, marked out of date, so the slip and Try again show.
        assertEquals(1, repo.now().plan?.version)
        assertEquals(RouteFreshness.OutOfDate, repo.now().freshness)
    }

    @Test
    fun theSameDriverSigningInAgainNeverGetsTheOldSignInsRead() = runTest(UnconfinedTestDispatcher()) {
        respondPlan(Plans.plan(1))
        val repo = repo()
        repo.state.first { it.plan != null }
        val gate = CompletableDeferred<Unit>()
        val asked = CompletableDeferred<Unit>()
        answers.addLast {
            asked.complete(Unit)
            gate.await()
            HttpStatusCode.OK to StockbridgeJson.encodeToString(DeliveryPlanOut.serializer(), Plans.plan(7))
        }
        val old = launch { repo.refresh() }
        asked.await()
        tokens.clear()
        repo.state.first { it.access == RouteAccess.SignedOut }
        respondPlan(Plans.plan(2))
        tokens.save(driver)
        repo.state.first { it.plan?.version == 2 }
        gate.complete(Unit)
        old.join()
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { kotlinx.coroutines.delay(SETTLE_MS) }
        assertEquals(2, repo.now().plan?.version)
    }

    @Test
    fun aSlowEarlierReadNeverReplacesALaterOne() = runTest(UnconfinedTestDispatcher()) {
        val slow = CompletableDeferred<Unit>()
        answers.addLast {
            slow.await()
            HttpStatusCode.OK to StockbridgeJson.encodeToString(DeliveryPlanOut.serializer(), Plans.plan(1))
        }
        val repo = repo()
        runCurrent()
        respondPlan(Plans.plan(3))
        val live = launch { repo.apply(event(EventType.ROUTE_UPDATED)) }
        runCurrent()
        live.join()
        assertEquals(3, repo.now().plan?.version)
        slow.complete(Unit)
        // Let the slow answer arrive (the mock engine answers off the test dispatcher), then check it was dropped.
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { kotlinx.coroutines.delay(SETTLE_MS) }
        assertEquals(3, repo.now().plan?.version)
    }

    @Test
    fun anotherRoleOrNoRouteNeverReadsARoute() = runTest(UnconfinedTestDispatcher()) {
        tokens.save(driver.copy(role = "SHOP_OWNER", shopIds = listOf("shop-1")))
        val repo = repo()
        runCurrent()
        assertEquals(RouteAccess.WrongRole, repo.now().access)
        tokens.save(driver.copy(routeIds = emptyList()))
        runCurrent()
        assertEquals(RouteAccess.NoRoute, repo.now().access)
        tokens.clear()
        runCurrent()
        assertEquals(RouteAccess.SignedOut, repo.now().access)
        assertEquals(0, calls)
    }
}
