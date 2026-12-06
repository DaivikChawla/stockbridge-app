package com.teamterra.stockbridge.feature.books

import com.teamterra.stockbridge.core.model.api.ReorderPage
import com.teamterra.stockbridge.core.network.ApiEndpoint
import com.teamterra.stockbridge.core.network.StockbridgeJson
import com.teamterra.stockbridge.core.network.shop.ShopApi
import com.teamterra.stockbridge.core.testing.FakeTokenStore
import com.teamterra.stockbridge.core.testing.testSession
import com.teamterra.stockbridge.feature.books.reorder.ReorderLoad
import com.teamterra.stockbridge.feature.books.reorder.ReorderViewModel
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Reopening Reorder after a send whose answer was lost: the receipt, never a fresh order to send again. */
@OptIn(ExperimentalCoroutinesApi::class)
class ReorderRecoveryTest {
    private val posts = mutableListOf<String>()
    private val vanDay = LocalDate.now(ZoneId.of("Asia/Kolkata")).plusDays(3).toString()

    @Before
    fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun reset() = Dispatchers.resetMain()

    private fun vm(list: HttpStatusCode, items: List<com.teamterra.stockbridge.core.model.api.ReorderOut>): ReorderViewModel {
        val client =
            HttpClient(
                MockEngine { req ->
                    val path = req.url.encodedPath
                    if (req.method == HttpMethod.Post) posts += path
                    val body =
                        when {
                            path == "/v1/shops/shop-1" -> StockbridgeJson.encodeToString(Samples.shop)

                            path.endsWith("/reorder-suggestions") && req.method == HttpMethod.Get ->
                                if (list == HttpStatusCode.OK) {
                                    StockbridgeJson.encodeToString(ReorderPage(items))
                                } else {
                                    """{"title":"down","status":503,"code":"unavailable"}"""
                                }

                            else -> StockbridgeJson.encodeToString(Samples.suggestion.copy(id = "sug-new", forOn = vanDay))
                        }
                    val status = if (path.endsWith("/reorder-suggestions") && req.method == HttpMethod.Get) list else HttpStatusCode.OK
                    respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
                }
            ) { install(ContentNegotiation) { json(StockbridgeJson) } }
        val endpoint = ApiEndpoint { "https://api.test" }
        val owner = testSession("https://api.test").copy(role = "SHOP_OWNER", shopIds = listOf("shop-1"))
        return ReorderViewModel(BooksApi(client, endpoint), ShopApi(client, endpoint), FakeTokenStore(owner))
    }

    /** The mock engine answers on its own threads: wait in real time for the screen to leave Loading. */
    private suspend fun settled(v: ReorderViewModel) =
        withContext(Dispatchers.Default) { withTimeout(TIMEOUT_MS) { v.ui.first { it.load != ReorderLoad.Loading } } }

    @Test
    fun aSentVanDayOrderOpensAsItsReceiptEvenWithAnOpenOneBeside() = runTest {
        val sent = Samples.suggestion.copy(id = "sug-sent", forOn = vanDay, status = "sent")
        val open = Samples.suggestion.copy(id = "sug-open", forOn = vanDay)
        val v = vm(HttpStatusCode.OK, listOf(open, sent))
        settled(v)
        assertEquals("sug-sent", v.ui.value.sent?.id)
        assertTrue("nothing new is made", posts.isEmpty())
    }

    @Test
    fun aFailedListReadMakesNoFreshSuggestion() = runTest {
        val v = vm(HttpStatusCode.ServiceUnavailable, emptyList())
        settled(v)
        assertEquals(ReorderLoad.Failed, v.ui.value.load)
        assertTrue("no fresh suggestion over a possibly sent order", posts.isEmpty())
    }

    private companion object {
        const val TIMEOUT_MS = 5_000L
    }
}
