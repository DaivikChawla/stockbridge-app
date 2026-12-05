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
    fun aLostWithdrawalAnswerKeepsTheConsentOff() = runTest {
        var reads = 0
        val consents =
            repo { req ->
                when {
                    req.method == HttpMethod.Get -> {
                        reads++
                        // First read: the mic is on. Later reads: the server did withdraw it.
                        respond("[${row("microphone", live = reads == 1)}]", headers = json)
                    }

                    else -> throw IOException("connection dropped after the server committed")
                }
            }
        consents.refresh("s")
        assertTrue(consents.state.value.micAllowed)
        val r = consents.revoke(ConsentKind.MICROPHONE)
        assertTrue(r is ApiResult.Failure)
        assertFalse(consents.state.value.micAllowed)
    }

    @Test
    fun aWithdrawalStaysOffWhenTheServerCannotBeReached() = runTest {
        var first = true
        val consents =
            repo { req ->
                if (req.method == HttpMethod.Get && first) {
                    first = false
                    respond("[${row("microphone", live = true)}]", headers = json)
                } else {
                    throw IOException("offline")
                }
            }
        consents.refresh("s")
        consents.revoke(ConsentKind.MICROPHONE)
        assertFalse(consents.state.value.micAllowed)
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
}
