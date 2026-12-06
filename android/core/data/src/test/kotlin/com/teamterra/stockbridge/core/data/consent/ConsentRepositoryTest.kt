package com.teamterra.stockbridge.core.data.consent

import com.teamterra.stockbridge.core.model.api.ConsentKind
import com.teamterra.stockbridge.core.network.ApiEndpoint
import com.teamterra.stockbridge.core.network.StockbridgeJson
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.core.network.shop.ShopApi
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Withdrawal (prompt 19 review): a lost or late answer must never switch a consent back on. */
class ConsentRepositoryTest {
    private val json = headersOf(HttpHeaders.ContentType, "application/json")

    private fun row(kind: String, live: Boolean) =
        """{"id":"c-$kind","shop_id":"s","user_id":"u","kind":"$kind","text_version":"mic-v1","locale":"en",""" +
            """"granted_at":"2026-12-05T10:00:00Z","revoked_at":${if (live) "null" else "\"2026-12-05T11:00:00Z\""},""" +
            """"assisted_by_user_id":null,"live":$live}"""

    private fun repo(handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData): ApiConsentRepository {
        val client = HttpClient(MockEngine { handler(it) }) {
            expectSuccess = false
            install(ContentNegotiation) { json(StockbridgeJson) }
        }
        return ApiConsentRepository(ShopApi(client, ApiEndpoint { "http://test" }))
    }

    @Test
    fun aFailedWithdrawalStaysOffAndRetriesWithTheSameKey() = runTest {
        val keys = mutableListOf<String?>()
        var revokeFails = true
        val consents =
            repo { req ->
                if (req.method == HttpMethod.Get) {
                    // The server still holds the grant until a revoke goes through.
                    respond("[${row("microphone", live = revokeFails)}]", headers = json)
                } else {
                    keys += req.headers["Idempotency-Key"]
                    if (revokeFails) throw IOException("offline")
                    respond(row("microphone", live = false), headers = json)
                }
            }
        consents.refresh("s")
        assertTrue(consents.state.value.micAllowed)
        assertTrue(consents.revoke(ConsentKind.MICROPHONE) is ApiResult.Failure)
        // Off here, shown as a withdrawal still to confirm, even after a fresh read that says it is live.
        consents.refresh("s")
        assertFalse(consents.state.value.micAllowed)
        assertTrue(ConsentKind.MICROPHONE in consents.state.value.withdrawing)
        // Try again: the same grant and the same key.
        revokeFails = false
        assertTrue(consents.revoke(ConsentKind.MICROPHONE) is ApiResult.Ok)
        assertEquals(2, keys.size)
        assertEquals(keys[0], keys[1])
        assertFalse(consents.state.value.micAllowed)
        assertTrue(consents.state.value.withdrawing.isEmpty())
    }

    @Test
    fun aReadDuringTheWithdrawalCannotSwitchItBackOn() = runTest {
        val revokeArrived = CompletableDeferred<Unit>()
        val commit = CompletableDeferred<Unit>()
        val consents =
            repo { req ->
                if (req.method == HttpMethod.Get) {
                    // Answered while the revoke is still in flight: the server has not committed it yet.
                    respond("[${row("microphone", live = true)}]", headers = json)
                } else {
                    revokeArrived.complete(Unit)
                    commit.await()
                    respond(row("microphone", live = false), headers = json)
                }
            }
        consents.refresh("s")
        val revoking = async { consents.revoke(ConsentKind.MICROPHONE) }
        revokeArrived.await()
        consents.refresh("s")
        assertFalse(consents.state.value.micAllowed)
        commit.complete(Unit)
        assertTrue(revoking.await() is ApiResult.Ok)
        assertFalse(consents.state.value.micAllowed)
        assertTrue(consents.state.value.withdrawing.isEmpty())
    }

    @Test
    fun anOlderReadFinishingAfterTheWithdrawalIsDropped() = runTest {
        val gate = CompletableDeferred<Unit>()
        var reads = 0
        val consents =
            repo { req ->
                when (req.method) {
                    HttpMethod.Get -> {
                        reads++
                        // The second read started before the withdrawal and answers after it, with the old state.
                        if (reads == 2) gate.await()
                        respond("[${row("microphone", live = true)}]", headers = json)
                    }

                    else -> respond(row("microphone", live = false), headers = json)
                }
            }
        consents.refresh("s")
        val late = async { consents.refresh("s") }
        testScheduler.advanceUntilIdle()
        consents.revoke(ConsentKind.MICROPHONE)
        gate.complete(Unit)
        late.await()
        assertFalse(consents.state.value.micAllowed)
    }

    @Test
    fun confirmUsesTheServersOwnAnswerNotTheStateHeldHere() = runTest {
        val getArrived = CompletableDeferred<Unit>()
        val answer = CompletableDeferred<Unit>()
        var micLive = true
        var gets = 0
        val consents =
            repo { req ->
                if (req.method == HttpMethod.Get) {
                    if (gets++ == 1) {
                        getArrived.complete(Unit)
                        answer.await()
                    }
                    respond("[${row("microphone", live = micLive)}]", headers = json)
                } else {
                    respond(row("data_use", live = true), headers = json)
                }
            }
        consents.refresh("s")
        assertTrue(consents.state.value.micAllowed)
        // The server withdrew the mic; while that read is on its way, a grant of another kind lands on this phone.
        micLive = false
        val confirm = async { consents.confirmLive("s", ConsentKind.MICROPHONE) }
        getArrived.await()
        consents.grant("s", ConsentKind.DATA_USE, com.teamterra.stockbridge.core.model.api.Locale.EN)
        answer.complete(Unit)
        val got = confirm.await()
        assertTrue(got is ApiResult.Ok)
        assertEquals("an overtaken read is no answer, never the old yes held here", null, (got as ApiResult.Ok).value)
    }
}
