package com.teamterra.stockbridge.feature.stock.data

import com.teamterra.stockbridge.core.model.api.LotOfferIn
import com.teamterra.stockbridge.core.model.api.LotOfferOut
import com.teamterra.stockbridge.core.model.api.ShopStockOut
import com.teamterra.stockbridge.core.model.api.StockCountCreate
import com.teamterra.stockbridge.core.model.api.StockCountOut
import com.teamterra.stockbridge.core.model.api.StockCountPage
import com.teamterra.stockbridge.core.network.ApiEndpoint
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.core.network.http.safeApiCall
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType

/**
 * The shop's shelf (task 23): its own stock view, and the helper's stock count. A count carries an `Idempotency-Key`
 * made once per count, so a retry or the outbox's replay never counts twice.
 */
class StockApi(private val client: HttpClient, private val endpoint: ApiEndpoint) {
    private suspend fun url(path: String) = "${endpoint.baseUrl().trimEnd('/')}/v1$path"

    suspend fun stock(shopId: String): ApiResult<ShopStockOut> = safeApiCall { client.get(url("/shops/$shopId/stock")) }

    suspend fun counts(shopId: String, limit: Int = RECENT): ApiResult<StockCountPage> = safeApiCall {
        client.get(url("/shops/$shopId/stock-counts")) { parameter("limit", limit) }
    }

    suspend fun count(body: StockCountCreate, key: String): ApiResult<StockCountOut> = safeApiCall {
        client.post(url(COUNT_PATH)) {
            header(IDEMPOTENCY_KEY, key)
            contentType(ContentType.Application.Json)
            setBody(body)
        }
    }

    /** p68: the owner offers [qty] units of a lot to other shops on the route; 0 withdraws the offer. */
    suspend fun offer(shopId: String, lotId: String, qty: Int, key: String): ApiResult<LotOfferOut> = safeApiCall {
        client.post(url("/shops/$shopId/lots/$lotId/offer")) {
            header(IDEMPOTENCY_KEY, key)
            contentType(ContentType.Application.Json)
            setBody(LotOfferIn(qty = qty))
        }
    }

    companion object {
        /** The outbox row's path for a count made with no network. */
        const val COUNT_PATH = "/stock-counts"
        const val OUTBOX_COUNT_PATH = "/v1$COUNT_PATH"
        private const val IDEMPOTENCY_KEY = "Idempotency-Key"
        private const val RECENT = 10
    }
}
