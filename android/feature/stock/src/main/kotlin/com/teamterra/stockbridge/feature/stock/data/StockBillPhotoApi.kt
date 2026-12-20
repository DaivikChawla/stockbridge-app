package com.teamterra.stockbridge.feature.stock.data

import com.teamterra.stockbridge.core.model.api.BillPhotoDraftOut
import com.teamterra.stockbridge.core.model.api.BillPhotoImageIn
import com.teamterra.stockbridge.core.model.api.BillPhotoTextIn
import com.teamterra.stockbridge.core.model.api.PackDateOut
import com.teamterra.stockbridge.core.model.api.PackDateTextIn
import com.teamterra.stockbridge.core.model.api.RecordInvoiceIn
import com.teamterra.stockbridge.core.model.api.RecordInvoiceOut
import com.teamterra.stockbridge.core.network.auth.StoredSession
import com.teamterra.stockbridge.core.network.auth.asSession
import com.teamterra.stockbridge.core.network.auth.v1
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.core.network.http.safeApiCall
import io.ktor.client.HttpClient
import io.ktor.client.plugins.timeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import javax.inject.Inject

/** Purchase bill photo draft API for shop stock intake (p79). Never writes stock on parse or stores images. */
class StockBillPhotoApi @Inject constructor(private val client: HttpClient) {
    suspend fun available(session: StoredSession, shopId: String): Boolean =
        safeApiCall<Unit> { client.get(session.v1(path(shopId))) { asSession(session) } } is ApiResult.Ok

    suspend fun extractImage(session: StoredSession, shopId: String, imageBase64: String): ApiResult<BillPhotoDraftOut> = safeApiCall {
        client.post(session.v1("${path(shopId)}/image")) {
            asSession(session)
            timeout {
                requestTimeoutMillis = 45_000L
                socketTimeoutMillis = 45_000L
            }
            contentType(ContentType.Application.Json)
            setBody(BillPhotoImageIn(imageBase64 = imageBase64))
        }
    }

    suspend fun parseText(session: StoredSession, shopId: String, text: String, invoiceRef: String? = null): ApiResult<BillPhotoDraftOut> =
        safeApiCall {
            client.post(session.v1("${path(shopId)}/parse")) {
                asSession(session)
                contentType(ContentType.Application.Json)
                setBody(BillPhotoTextIn(text = text, invoiceRef = invoiceRef))
            }
        }

    suspend fun parsePackDate(session: StoredSession, shopId: String, text: String): ApiResult<PackDateOut> = safeApiCall {
        client.post(session.v1("${path(shopId)}/pack-date")) {
            asSession(session)
            contentType(ContentType.Application.Json)
            setBody(PackDateTextIn(text = text))
        }
    }

    suspend fun recordInvoice(
        session: StoredSession,
        shopId: String,
        invoiceRef: String,
        receiptCount: Int,
        key: String
    ): ApiResult<RecordInvoiceOut> = safeApiCall {
        client.post(session.v1("${path(shopId)}/record-invoice")) {
            asSession(session)
            header("Idempotency-Key", key)
            contentType(ContentType.Application.Json)
            setBody(RecordInvoiceIn(invoiceRef = invoiceRef, receiptCount = receiptCount))
        }
    }

    private fun path(shopId: String) = "/shops/$shopId/stock-intake/bill-photo"
}
