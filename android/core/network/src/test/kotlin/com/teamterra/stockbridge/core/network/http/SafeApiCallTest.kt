package com.teamterra.stockbridge.core.network.http

import com.teamterra.stockbridge.core.model.api.Me
import com.teamterra.stockbridge.core.network.StockbridgeJson
import com.teamterra.stockbridge.core.network.auth.AuthPlugin
import com.teamterra.stockbridge.core.network.auth.SessionEvents
import com.teamterra.stockbridge.core.testing.FakeTokenStore
import com.teamterra.stockbridge.core.testing.testSession
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import java.io.IOException
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SafeApiCallTest {
    private val json = headersOf(HttpHeaders.ContentType, "application/json")
    private val seen = mutableListOf<String?>()

    private fun client(status: HttpStatusCode, body: String, events: SessionEvents? = null) = HttpClient(
        MockEngine { request ->
            seen += request.headers[HttpHeaders.Authorization]
            respond(body, status, json)
        }
    ) {
        install(ContentNegotiation) { json(StockbridgeJson) }
        install(AuthPlugin) {
            tokenStore = FakeTokenStore(testSession("https://api.test"))
            sessionEvents = events
        }
    }

    @Test
    fun problemBodyBecomesHttpErrorWithItsCode() = runTest {
        val body = """{"title":"This offer changed","status":409,"code":"request_closed"}"""
        val result = safeApiCall<Me> { client(HttpStatusCode.Conflict, body).get("https://api.test/v1/me") }
        val error = (result as ApiResult.Failure).error as ApiError.Http
        assertEquals(409, error.status)
        assertEquals("request_closed", error.code)
    }

    @Test
    fun unauthorizedIsReportedAndSignsOut() = runTest(UnconfinedTestDispatcher()) {
        val events = SessionEvents()
        val signOut = async { events.signOuts.first() }
        val result = safeApiCall<Me> { client(HttpStatusCode.Unauthorized, "", events).get("https://api.test/v1/me") }
        assertTrue((result as ApiResult.Failure).error is ApiError.Unauthorized)
        assertEquals("http_401", signOut.await().reason)
    }

    @Test
    fun bearerGoesOnlyToTheIssuingServer() = runTest {
        safeApiCall<Unit> { client(HttpStatusCode.NoContent, "").get("https://api.test/v1/me") }
        safeApiCall<Unit> { client(HttpStatusCode.NoContent, "").get("https://elsewhere.test/v1/me") }
        assertEquals("Bearer test-token", seen[0])
        assertNull(seen[1])
    }

    @Test
    fun ioErrorsAreOfflineAndBadBodiesAreDecodeErrors() = runTest {
        val offline = safeApiCall<Me> { throw IOException("no route") }
        assertEquals(ApiError.Offline, (offline as ApiResult.Failure).error)
        val bad = safeApiCall<Me> { client(HttpStatusCode.OK, """{"nope":1}""").get("https://api.test/v1/me") }
        assertTrue((bad as ApiResult.Failure).error is ApiError.Decode)
    }
}
