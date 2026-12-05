package com.teamterra.stockbridge.feature.counter.data

import com.teamterra.stockbridge.core.model.api.CounterClose
import com.teamterra.stockbridge.core.model.api.CounterOut
import com.teamterra.stockbridge.core.model.api.HeardIn
import com.teamterra.stockbridge.core.model.api.HeardOut
import com.teamterra.stockbridge.core.model.api.Locale
import com.teamterra.stockbridge.core.model.api.LotView
import com.teamterra.stockbridge.core.model.api.ManualSaleIn
import com.teamterra.stockbridge.core.model.api.PaymentIn
import com.teamterra.stockbridge.core.model.api.PaymentOut
import com.teamterra.stockbridge.core.model.api.SaleAnswer
import com.teamterra.stockbridge.core.model.api.SaleOut
import com.teamterra.stockbridge.core.network.ApiEndpoint
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.core.network.http.safeApiCall
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType

/** The counter endpoints (prompt 14, ARCHITECTURE section 10 a to d). Every write carries an `Idempotency-Key`. */
class CounterApi(private val client: HttpClient, private val endpoint: ApiEndpoint) {
    private suspend fun url(path: String) = "${endpoint.baseUrl().trimEnd('/')}/v1$path"

    suspend fun counter(shopId: String): ApiResult<CounterOut> = safeApiCall { client.get(url("/counter/$shopId")) }

    suspend fun heard(shopId: String, text: String, utteranceId: String, locale: Locale, key: String): ApiResult<HeardOut> = safeApiCall {
        client.post(url("/counter/$shopId/heard")) {
            header(IDEMPOTENCY_KEY, key)
            contentType(ContentType.Application.Json)
            setBody(HeardIn(text, utteranceId, locale))
        }
    }

    suspend fun payment(body: PaymentIn, key: String): ApiResult<PaymentOut> = safeApiCall {
        client.post(url("/payments/notification")) {
            header(IDEMPOTENCY_KEY, key)
            contentType(ContentType.Application.Json)
            setBody(body)
        }
    }

    suspend fun answer(saleId: String, body: SaleAnswer, key: String): ApiResult<SaleOut> = safeApiCall {
        client.post(url("/sales/$saleId/answer")) {
            header(IDEMPOTENCY_KEY, key)
            contentType(ContentType.Application.Json)
            setBody(body)
        }
    }

    suspend fun closeCash(shopId: String, body: CounterClose, key: String): ApiResult<SaleOut> = safeApiCall {
        client.post(url("/counter/$shopId/close")) {
            header(IDEMPOTENCY_KEY, key)
            contentType(ContentType.Application.Json)
            setBody(body)
        }
    }

    /** Manual-mode bill; the counter uses it only for the demo's Simulated sale (`simulated_upi`). */
    suspend fun createSale(body: ManualSaleIn, key: String): ApiResult<SaleOut> = safeApiCall {
        client.post(url("/sales")) {
            header(IDEMPOTENCY_KEY, key)
            contentType(ContentType.Application.Json)
            setBody(body)
        }
    }

    suspend fun sale(saleId: String): ApiResult<SaleOut> = safeApiCall { client.get(url("/sales/$saleId")) }

    suspend fun lots(shopId: String): ApiResult<List<LotView>> = safeApiCall { client.get(url("/shops/$shopId/lots")) }

    companion object {
        const val IDEMPOTENCY_KEY = "Idempotency-Key"
        const val SALES_PATH = "/v1/sales"

        fun answerPath(saleId: String) = "/v1/sales/$saleId/answer"

        fun closePath(shopId: String) = "/v1/counter/$shopId/close"
    }
}
