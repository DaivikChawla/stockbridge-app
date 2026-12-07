package com.teamterra.stockbridge.feature.books

import com.teamterra.stockbridge.core.network.ApiEndpoint
import com.teamterra.stockbridge.core.network.StockbridgeJson
import com.teamterra.stockbridge.core.network.http.ApiError
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.feature.books.reorder.Order
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BooksApiTest {
    private val seen = mutableListOf<HttpRequestData>()

    private fun api(status: HttpStatusCode, body: String): BooksApi {
        val client =
            HttpClient(
                MockEngine { req ->
                    seen += req
                    respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
                }
            ) { install(ContentNegotiation) { json(StockbridgeJson) } }
        return BooksApi(client, ApiEndpoint { "https://api.test" })
    }

    private fun problem(status: Int, code: String) = """{"title":"$code","status":$status,"code":"$code"}"""

    @Test
    fun parseReadsBackWithoutAKeyAndRefusesUnclearWords() = runTest {
        val ok = api(
            HttpStatusCode.OK,
            """{"customer_label":"Sharma ji","amount_paise":12000}"""
        ).parseKhata("shop-1", "Sharma ji 120 udhaar")
        assertEquals(12000, (ok as ApiResult.Ok).value.amountPaise)
        assertEquals("/v1/shops/shop-1/khata/parse", seen.last().url.encodedPath)
        assertNull(seen.last().headers[BooksApi.IDEMPOTENCY_KEY])
        val bad = api(HttpStatusCode.UnprocessableEntity, problem(422, "not_understood")).parseKhata("shop-1", "udhaar likho")
        assertEquals("not_understood", ((bad as ApiResult.Failure).error as ApiError.Http).code)
    }

    @Test
    fun sendCarriesTheKeyAndTheAcceptedOverageAndSurfacesOverBudget() = runTest {
        val order = Order.of(Samples.suggestion, 176000)
        val r = api(HttpStatusCode.Conflict, problem(409, "over_budget")).sendReorder("sug-1", order.body(order.overPaise), "key-1")
        val e = (r as ApiResult.Failure).error as ApiError.Http
        assertEquals(409, e.status)
        assertEquals("over_budget", e.code)
        val req = seen.last()
        assertEquals("/v1/reorder-suggestions/sug-1/send", req.url.encodedPath)
        assertEquals("key-1", req.headers[BooksApi.IDEMPOTENCY_KEY])
        val sent = String((req.body as io.ktor.http.content.OutgoingContent.ByteArrayContent).bytes())
        assertTrue(sent, sent.contains("\"over_budget_accepted_paise\":72000"))
    }

    @Test
    fun theSentOrderIsLookedUpByItsVanDay() = runTest {
        api(HttpStatusCode.OK, """{"items":[]}""").sentFor("shop-1", "2026-12-10")
        val req = seen.last()
        assertEquals("/v1/shops/shop-1/reorder-suggestions", req.url.encodedPath)
        assertEquals("2026-12-10", req.url.parameters["for_on"])
        assertEquals("sent", req.url.parameters["status"])
    }

    @Test
    fun khataForOneCustomer() = runTest {
        val r = api(HttpStatusCode.OK, """{"entries":[],"balances":[],"total_due_paise":0}""").khata("shop-1", "Sharma ji")
        assertNotNull((r as ApiResult.Ok).value)
        assertEquals("Sharma ji", seen.last().url.parameters["customer"])
    }
}
