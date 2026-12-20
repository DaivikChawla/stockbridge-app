package com.teamterra.stockbridge.feature.books

import com.teamterra.stockbridge.core.model.api.DocumentPage
import com.teamterra.stockbridge.core.model.api.KhataBook
import com.teamterra.stockbridge.core.model.api.KhataCreate
import com.teamterra.stockbridge.core.model.api.KhataEntryOut
import com.teamterra.stockbridge.core.model.api.KhataHeard
import com.teamterra.stockbridge.core.model.api.KhataParsed
import com.teamterra.stockbridge.core.model.api.ReorderOut
import com.teamterra.stockbridge.core.model.api.ReorderPage
import com.teamterra.stockbridge.core.model.api.ReorderSend
import com.teamterra.stockbridge.core.model.api.WeeklyReportOut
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
 * The shop's own books (task 23): khata, the weekly reorder and the weekly report. Writes carry an `Idempotency-Key`
 * made once per tap, so a retry after a timeout never applies twice.
 */
class BooksApi(private val client: HttpClient, private val endpoint: ApiEndpoint) {
    private suspend fun url(path: String) = "${endpoint.baseUrl().trimEnd('/')}/v1$path"

    suspend fun khata(shopId: String, customer: String? = null): ApiResult<KhataBook> = safeApiCall {
        client.get(url("/shops/$shopId/khata")) { customer?.let { parameter("customer", it) } }
    }

    suspend fun addKhata(shopId: String, body: KhataCreate, key: String): ApiResult<KhataEntryOut> = safeApiCall {
        client.post(url(khataPath(shopId).removePrefix("/v1"))) {
            header(IDEMPOTENCY_KEY, key)
            contentType(ContentType.Application.Json)
            setBody(body)
        }
    }

    /** Spoken words read back as a name and an amount. Writes nothing; the owner's tap saves it. */
    suspend fun parseKhata(shopId: String, text: String): ApiResult<KhataParsed> = safeApiCall {
        client.post(url("/shops/$shopId/khata/parse")) {
            contentType(ContentType.Application.Json)
            setBody(KhataHeard(text))
        }
    }

    suspend fun reorders(shopId: String): ApiResult<ReorderPage> = safeApiCall { client.get(url("/shops/$shopId/reorder-suggestions")) }

    /** This shop's sent order for one van day, however many newer suggestions there are (task 24). */
    suspend fun sentFor(shopId: String, forOn: String): ApiResult<ReorderPage> = safeApiCall {
        client.get(url("/shops/$shopId/reorder-suggestions")) {
            parameter("for_on", forOn)
            parameter("status", "sent")
        }
    }

    suspend fun newReorder(shopId: String, key: String): ApiResult<ReorderOut> = safeApiCall {
        client.post(url("/shops/$shopId/reorder-suggestions")) { header(IDEMPOTENCY_KEY, key) }
    }

    suspend fun sendReorder(suggestionId: String, body: ReorderSend, key: String): ApiResult<ReorderOut> = safeApiCall {
        client.post(url("/reorder-suggestions/$suggestionId/send")) {
            header(IDEMPOTENCY_KEY, key)
            contentType(ContentType.Application.Json)
            setBody(body)
        }
    }

    /** The shop's own drafts from the distributor: credit notes for stock sent back, invoices, clearance bills. */
    suspend fun documents(shopId: String): ApiResult<DocumentPage> = safeApiCall {
        client.get(url("/documents")) { parameter("shop_id", shopId) }
    }

    suspend fun weeklyReport(shopId: String): ApiResult<WeeklyReportOut> = safeApiCall { client.get(url("/shops/$shopId/weekly-report")) }

    companion object {
        const val IDEMPOTENCY_KEY = "Idempotency-Key"

        /** The khata write path, also used for an entry saved in the outbox with no network. */
        fun khataPath(shopId: String) = "/v1/shops/$shopId/khata"
    }
}
