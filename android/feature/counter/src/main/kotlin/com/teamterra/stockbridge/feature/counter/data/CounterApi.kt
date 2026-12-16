package com.teamterra.stockbridge.feature.counter.data

import com.teamterra.stockbridge.core.model.api.CounterClose
import com.teamterra.stockbridge.core.model.api.CounterEdit
import com.teamterra.stockbridge.core.model.api.CounterOut
import com.teamterra.stockbridge.core.model.api.DemoLineOut
import com.teamterra.stockbridge.core.model.api.HeardIn
import com.teamterra.stockbridge.core.model.api.HeardOut
import com.teamterra.stockbridge.core.model.api.KhataBook
import com.teamterra.stockbridge.core.model.api.Locale
import com.teamterra.stockbridge.core.model.api.LotView
import com.teamterra.stockbridge.core.model.api.ManualSaleIn
import com.teamterra.stockbridge.core.model.api.ParseIn
import com.teamterra.stockbridge.core.model.api.ParseOut
import com.teamterra.stockbridge.core.model.api.PaymentIn
import com.teamterra.stockbridge.core.model.api.PaymentOut
import com.teamterra.stockbridge.core.model.api.SaleAnswer
import com.teamterra.stockbridge.core.model.api.SaleEditIn
import com.teamterra.stockbridge.core.model.api.SaleOut
import com.teamterra.stockbridge.core.model.api.SalePage
import com.teamterra.stockbridge.core.model.api.TopItemOut
import com.teamterra.stockbridge.core.network.ApiEndpoint
import com.teamterra.stockbridge.core.network.auth.StoredSession
import com.teamterra.stockbridge.core.network.auth.asSession
import com.teamterra.stockbridge.core.network.auth.v1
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

/** The counter endpoints (prompt 14, ARCHITECTURE section 10 a to d). Every write carries an `Idempotency-Key`. */
class CounterApi(private val client: HttpClient, private val endpoint: ApiEndpoint) {
    private suspend fun url(path: String) = "${endpoint.baseUrl().trimEnd('/')}/v1$path"

    suspend fun counter(shopId: String): ApiResult<CounterOut> = safeApiCall { client.get(url("/counter/$shopId")) }

    suspend fun edit(shopId: String, body: CounterEdit, key: String, session: StoredSession): ApiResult<CounterOut> = safeApiCall {
        client.post(session.v1("/counter/$shopId/edit")) {
            asSession(session)
            header(IDEMPOTENCY_KEY, key)
            contentType(ContentType.Application.Json)
            setBody(body)
        }
    }

    /** [session]: send as that login, to its server (ADR-035, task 24b); null sends as whoever is signed in. */
    suspend fun heard(
        shopId: String,
        text: String,
        utteranceId: String,
        locale: Locale,
        key: String,
        session: StoredSession? = null
    ): ApiResult<HeardOut> = safeApiCall {
        client.post(session?.v1("/counter/$shopId/heard") ?: url("/counter/$shopId/heard")) {
            session?.let(::asSession)
            header(IDEMPOTENCY_KEY, key)
            contentType(ContentType.Application.Json)
            setBody(HeardIn(text, utteranceId, locale))
        }
    }

    /** [session]: the login the alert was shown to, and its server (task 24b); null sends as whoever is signed in. */
    suspend fun payment(body: PaymentIn, key: String, session: StoredSession? = null): ApiResult<PaymentOut> = safeApiCall {
        client.post(session?.v1("/payments/notification") ?: url("/payments/notification")) {
            session?.let(::asSession)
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

    /**
     * A Manual-mode bill (task 21), and the demo's Simulated sale (`simulated_upi`). [session]: send as that login, to
     * its server (ADR-035); null sends as whoever is signed in.
     */
    suspend fun createSale(body: ManualSaleIn, key: String, session: StoredSession? = null): ApiResult<SaleOut> = safeApiCall {
        client.post(session?.v1("/sales") ?: url("/sales")) {
            session?.let(::asSession)
            header(IDEMPOTENCY_KEY, key)
            contentType(ContentType.Application.Json)
            setBody(body)
        }
    }

    /** Demo mode only: the server's own lines for the demo panel (404 outside demo mode). */
    suspend fun demoLines(): ApiResult<List<DemoLineOut>> = safeApiCall { client.get(url("/counter/demo-lines")) }

    suspend fun sale(saleId: String): ApiResult<SaleOut> = safeApiCall { client.get(url("/sales/$saleId")) }

    suspend fun lots(shopId: String): ApiResult<List<LotView>> = safeApiCall { client.get(url("/shops/$shopId/lots")) }

    /** Manual's tiles: the shop's most-sold items, fixed for the day. */
    suspend fun topItems(shopId: String): ApiResult<List<TopItemOut>> = safeApiCall { client.get(url("/shops/$shopId/top-items")) }

    /** Manual's spoken items read back as lines; the server writes nothing. */
    suspend fun parse(shopId: String, body: ParseIn, session: StoredSession? = null): ApiResult<ParseOut> = safeApiCall {
        client.post(session?.v1("/counter/$shopId/parse") ?: url("/counter/$shopId/parse")) {
            session?.let(::asSession)
            contentType(ContentType.Application.Json)
            setBody(body)
        }
    }

    /** The shop's bills, newest first, made at or after [since] (ISO time). */
    suspend fun sales(shopId: String, since: String?, cursor: String? = null): ApiResult<SalePage> = safeApiCall {
        client.get(url("/sales")) {
            parameter("shop_id", shopId)
            parameter("limit", PAGE)
            since?.let { parameter("since", it) }
            cursor?.let { parameter("cursor", it) }
        }
    }

    suspend fun editSale(saleId: String, body: SaleEditIn, key: String): ApiResult<SaleOut> = safeApiCall {
        client.post(url("/sales/$saleId/edit")) {
            header(IDEMPOTENCY_KEY, key)
            contentType(ContentType.Application.Json)
            setBody(body)
        }
    }

    /** The khata's customer names, for "On khata". */
    suspend fun khata(shopId: String): ApiResult<KhataBook> = safeApiCall { client.get(url("/shops/$shopId/khata")) }

    companion object {
        const val IDEMPOTENCY_KEY = "Idempotency-Key"
        const val SALES_PATH = "/v1/sales"
        private const val PAGE = 100

        fun answerPath(saleId: String) = "/v1/sales/$saleId/answer"

        fun closePath(shopId: String) = "/v1/counter/$shopId/close"
    }
}
