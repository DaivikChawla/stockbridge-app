package com.teamterra.stockbridge.feature.stock.data

import com.teamterra.stockbridge.core.model.api.CatalogueItemOut
import com.teamterra.stockbridge.core.model.api.StockIntakeBatchIn
import com.teamterra.stockbridge.core.model.api.StockIntakeBatchOut
import com.teamterra.stockbridge.core.model.api.StockIntakeIn
import com.teamterra.stockbridge.core.model.api.StockIntakeOut
import com.teamterra.stockbridge.core.model.api.StockWorkbookRow
import com.teamterra.stockbridge.core.network.auth.StoredSession
import com.teamterra.stockbridge.core.network.auth.asSession
import com.teamterra.stockbridge.core.network.auth.v1
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.core.network.http.safeApiCall
import io.ktor.client.HttpClient
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import javax.inject.Inject

class StockIntakeApi @Inject constructor(private val client: HttpClient) {
    suspend fun available(session: StoredSession, shopId: String): Boolean =
        safeApiCall<Unit> { client.get(session.v1(path(shopId))) { asSession(session) } } is ApiResult.Ok

    suspend fun catalogue(session: StoredSession): ApiResult<List<CatalogueItemOut>> =
        safeApiCall { client.get(session.v1("/catalogue")) { asSession(session) } }

    suspend fun receive(session: StoredSession, shopId: String, draft: StockIntakeIn, key: String): ApiResult<StockIntakeOut> =
        safeApiCall {
            client.post(session.v1(path(shopId))) {
                asSession(session)
                header("Idempotency-Key", key)
                contentType(ContentType.Application.Json)
                setBody(draft)
            }
        }

    suspend fun workbook(session: StoredSession, shop: String, bytes: ByteArray): ApiResult<List<StockWorkbookRow>> = safeApiCall {
        client.post(session.v1("${path(shop)}/workbook")) {
            asSession(session)
            setBody(
                MultiPartFormDataContent(
                    formData {
                        append(
                            "file",
                            bytes,
                            Headers.build {
                                append(HttpHeaders.ContentDisposition, "filename=stock.xlsx")
                            }
                        )
                    }
                )
            )
        }
    }

    suspend fun receiveBatch(session: StoredSession, shop: String, rows: List<StockIntakeIn>, key: String): ApiResult<StockIntakeBatchOut> =
        safeApiCall {
            client.post(session.v1("${path(shop)}/batch")) {
                asSession(session)
                header("Idempotency-Key", key)
                contentType(ContentType.Application.Json)
                setBody(StockIntakeBatchIn(rows))
            }
        }

    private fun path(shopId: String) = "/shops/$shopId/stock-intake"
}
