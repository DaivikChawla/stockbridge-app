package com.teamterra.stockbridge.core.data.outbox

import com.teamterra.stockbridge.core.model.api.Problem
import com.teamterra.stockbridge.core.network.http.ApiError
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.core.testing.FakeTokenStore
import com.teamterra.stockbridge.core.testing.testSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeOutboxDao : OutboxDao {
    val rows = MutableStateFlow<List<OutboxEntity>>(emptyList())

    override suspend fun insert(row: OutboxEntity): Long {
        val id = (rows.value.maxOfOrNull { it.id } ?: 0) + 1
        rows.value = rows.value + row.copy(id = id)
        return id
    }

    override suspend fun pending(baseUrl: String, userId: String) =
        rows.value.filter { it.baseUrl == baseUrl && it.userId == userId && it.state == OutboxState.Pending }.sortedBy { it.id }

    override suspend fun update(id: Long, state: OutboxState, attempts: Int, errorCode: String?, now: Long) {
        rows.value = rows.value.map { if (it.id == id) it.copy(state = state, attempts = attempts, lastErrorCode = errorCode) else it }
    }

    override suspend fun finish(id: Long, state: OutboxState, attempts: Int, errorCode: String?, body: String, now: Long) {
        rows.value =
            rows.value.map {
                if (it.id ==
                    id
                ) {
                    it.copy(state = state, attempts = attempts, lastErrorCode = errorCode, bodyJson = body)
                } else {
                    it
                }
            }
    }

    override fun observe(scopeKind: String, scopeId: String, baseUrl: String, userId: String): Flow<List<OutboxEntity>> =
        rows.map { r -> r.filter { it.scopeKind == scopeKind && it.scopeId == scopeId && it.baseUrl == baseUrl && it.userId == userId } }

    override fun pendingCount(baseUrl: String, userId: String): Flow<Int> =
        rows.map { r -> r.count { it.state == OutboxState.Pending && it.baseUrl == baseUrl && it.userId == userId } }

    override suspend fun pendingFor(baseUrl: String, userId: String, path: String): OutboxEntity? =
        rows.value.firstOrNull { it.baseUrl == baseUrl && it.userId == userId && it.path == path && it.state == OutboxState.Pending }

    override suspend fun deleteRefused(id: Long) {
        rows.value = rows.value.filterNot { it.id == id && (it.state == OutboxState.Rejected || it.state == OutboxState.Failed) }
    }

    override suspend fun deleteSentBefore(before: Long) = Unit

    fun state(id: Long) = rows.value.first { it.id == id }.state
}

class OutboxSenderTest {
    private val base = "https://api.test"
    private val dao = FakeOutboxDao()
    private val tokens = FakeTokenStore(testSession(base, userId = "owner-1"))
    private val sentKeys = mutableListOf<String>()
    private val answers = ArrayDeque<ApiResult<Unit>>()
    private var onSend: suspend () -> Unit = {}
    private val sender =
        OutboxSender(dao, { row, _ ->
            sentKeys += row.idempotencyKey
            onSend()
            answers.removeFirstOrNull() ?: ApiResult.Ok(Unit)
        }, tokens)

    private suspend fun row(
        kind: OutboxKind = OutboxKind.Sale,
        user: String = "owner-1",
        key: String = "k${dao.rows.value.size + 1}",
        body: String = "{}"
    ) = dao.insert(
        OutboxEntity(
            baseUrl = base,
            userId = user,
            scopeKind = "shop",
            scopeId = "shop-1",
            kind = kind,
            method = "POST",
            path = "/v1/sales",
            bodyJson = body,
            idempotencyKey = key,
            createdAt = 0
        )
    )

    private fun http(status: Int, code: String) =
        ApiResult.Failure(ApiError.Http(status, Problem(title = code, status = status, code = code)))

    @Test
    fun sendsOnlyTheSignedInUsersRowsInOrder() = runTest {
        val a = row()
        val other = row(user = "owner-2")
        val b = row()
        val result = sender.drain()
        assertEquals(2, result.sent)
        assertEquals(listOf("k1", "k3"), sentKeys)
        assertEquals(OutboxState.Sent, dao.state(a))
        assertEquals(OutboxState.Sent, dao.state(b))
        assertEquals(OutboxState.Pending, dao.state(other))
    }

    @Test
    fun aLostResponseIsRetriedWithTheSameKey() = runTest {
        val a = row(key = "sale-uuid")
        answers += ApiResult.Failure(ApiError.Timeout)
        assertTrue(sender.drain().retryLater)
        assertEquals(OutboxState.Pending, dao.state(a))
        sender.drain()
        assertEquals(listOf("sale-uuid", "sale-uuid"), sentKeys)
        assertEquals(OutboxState.Sent, dao.state(a))
    }

    @Test
    fun aClosedOfferIsRejectedAndTheNextRowStillGoes() = runTest {
        val answer = row(kind = OutboxKind.Answer)
        val next = row(kind = OutboxKind.Answer)
        answers += http(409, "request_closed")
        val result = sender.drain()
        assertEquals(OutboxState.Rejected, dao.state(answer))
        assertEquals(OutboxState.Sent, dao.state(next))
        assertFalse(result.retryLater)
    }

    @Test
    fun aBusyKindWaitsButOtherKindsGo() = runTest {
        val sale1 = row(kind = OutboxKind.Sale)
        val sale2 = row(kind = OutboxKind.Sale)
        val count = row(kind = OutboxKind.StockCount)
        answers += http(409, "idempotency_in_progress")
        val result = sender.drain()
        assertTrue(result.retryLater)
        assertEquals(OutboxState.Pending, dao.state(sale1))
        assertEquals(OutboxState.Pending, dao.state(sale2))
        assertEquals(OutboxState.Sent, dao.state(count))
    }

    @Test
    fun mismatchAndOther4xxAreFinal() = runTest {
        val a = row()
        val b = row(kind = OutboxKind.DeliveryCount)
        answers += http(422, "idempotency_mismatch")
        answers += http(404, "not_found")
        val result = sender.drain()
        assertEquals(OutboxState.Failed, dao.state(a))
        assertEquals(OutboxState.Failed, dao.state(b))
        assertFalse(result.retryLater)
    }

    @Test
    fun offlineStopsEverythingAndUnauthorizedAsksForSignIn() = runTest {
        row()
        row(kind = OutboxKind.Answer)
        answers += ApiResult.Failure(ApiError.Offline)
        assertTrue(sender.drain().retryLater)
        assertEquals(1, sentKeys.size)
        answers += ApiResult.Failure(ApiError.Unauthorized(null))
        assertTrue(sender.drain().needsSignIn)
    }

    @Test
    fun noSessionSendsNothing() = runTest {
        row()
        tokens.clear()
        assertTrue(sender.drain().needsSignIn)
        assertTrue(sentKeys.isEmpty())
    }

    @Test
    fun anotherAccountSigningInStopsTheDrain() = runTest {
        val a = row()
        val b = row()
        onSend = { tokens.save(testSession(base, userId = "owner-2")) }
        val result = sender.drain()
        assertTrue(result.retryLater)
        assertEquals(listOf("k1"), sentKeys)
        assertEquals(OutboxState.Sent, dao.state(a))
        assertEquals(OutboxState.Pending, dao.state(b))
    }

    @Test
    fun aSentRowKeepsNoBodyAndAnAlreadyAnsweredReplayCountsAsSent() = runTest {
        val a = row()
        answers += http(409, "not_waiting")
        val b = row()
        answers += http(409, "route_changed")
        val result = sender.drain()
        assertEquals(OutboxState.Sent, dao.state(a))
        assertEquals("", dao.rows.value.first { it.id == a }.bodyJson)
        assertEquals(OutboxState.Pending, dao.state(b))
        assertEquals("{}", dao.rows.value.first { it.id == b }.bodyJson)
        assertTrue(result.retryLater)
    }

    @Test
    fun aRowThatFailedForGoodKeepsNoBody() = runTest {
        val a = row()
        answers += http(422, "idempotency_mismatch")
        sender.drain()
        assertEquals(OutboxState.Failed, dao.state(a))
        assertEquals("", dao.rows.value.first { it.id == a }.bodyJson)
    }

    /** Issue #56 (money): another bill has the payment, so this one was not saved. It used to be counted as sent. */
    @Test
    fun aBillWhosePaymentIsOnAnotherBillFailsAndKeepsItsItems() = runTest {
        val tapped =
            row(
                body = """{"shop_id":"shop-1","items":[{"item_id":"maggi_14","qty":2}],"paid_paise":2800,"payment_source":"upi",
                "payment_id":"p1","client_created_at":"2026-12-11T10:00:00Z"}"""
            )
        val spoken =
            row(
                body = """{"shop_id":"shop-1","text":"two Maggi","paid_paise":2800,"payment_source":"upi","khata_label":"Ramesh",
                "notification_hash":"digest"}"""
            )
        answers += http(409, "payment_used")
        answers += http(409, "payment_used")
        val result = sender.drain()
        assertEquals(0, result.sent)
        listOf(tapped, spoken).forEach { assertEquals(OutboxState.Failed, dao.state(it)) }
        val kept = dao.rows.value.first { it.id == tapped }
        assertEquals("payment_used", kept.lastErrorCode)
        assertTrue(kept.bodyJson.contains("maggi_14") && kept.bodyJson.contains("2800"))
        // The amount stays, the words heard, the name and the alert's digest never do.
        val words = dao.rows.value.first { it.id == spoken }.bodyJson
        assertTrue(words.contains("2800"))
        assertFalse(words.contains("two Maggi") || words.contains("Ramesh") || words.contains("digest"))
    }

    @Test
    fun aRefusedBillLeavesOnlyWhenTheOwnerHasSeenIt() = runTest {
        val refused = row(body = """{"shop_id":"shop-1","paid_paise":2800,"payment_source":"upi"}""")
        answers += http(409, "payment_used")
        val outbox = Outbox(dao, sender, tokens, { null }, backgroundScope)
        outbox.drainOnce()
        val waiting = row()
        outbox.dismiss(waiting)
        assertEquals("a bill still waiting is never removed", 2, dao.rows.value.size)
        outbox.dismiss(refused)
        assertEquals(listOf(waiting), dao.rows.value.map { it.id })
    }

    /** p18 review note: rows another account left behind never count as this account's waiting writes. */
    @Test
    fun pendingCountAndRowsAreTheSignedInAccountsOnly() = runTest {
        row(user = "owner-2")
        row()
        row()
        val outbox = Outbox(dao, sender, tokens, { null }, backgroundScope)
        assertEquals(2, outbox.pendingCount.first())
        assertEquals(2, outbox.observe(OutboxScope.shop("shop-1")).first().size)
        tokens.save(testSession(base, userId = "owner-2"))
        assertEquals(1, outbox.pendingCount.first())
        tokens.clear()
        assertEquals(0, outbox.pendingCount.first())
        assertTrue(outbox.observe(OutboxScope.shop("shop-1")).first().isEmpty())
    }

    @Test
    fun enqueueForKeepsTheLoginItWasMadeUnder() = runTest {
        val outbox = Outbox(dao, sender, tokens, { null }, backgroundScope)
        val other = testSession(base, userId = "owner-9")
        outbox.enqueueFor(other, OutboxKind.Answer, "/v1/requests/r1/answer", "{}", OutboxScope.shop("shop-1"))
        assertEquals("owner-9", dao.rows.value.single().userId)
        assertEquals("owner-9", outbox.pendingFor(other, "/v1/requests/r1/answer")?.userId)
        assertNull(outbox.pendingFor(testSession(base, userId = "owner-1"), "/v1/requests/r1/answer"))
    }

    @Test
    fun aStaleRefusalNeverClearsANewerLogin() = runTest {
        tokens.save(testSession(base, userId = "owner-1").copy(token = "new-token"))
        tokens.clearIf("old-token")
        assertEquals("new-token", tokens.current()?.token)
        tokens.clearIf("new-token")
        assertNull(tokens.current())
    }
}
