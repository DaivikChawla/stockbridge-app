package com.teamterra.stockbridge.feature.stock.data

import com.teamterra.stockbridge.core.model.api.CatalogueItemOut
import com.teamterra.stockbridge.core.model.api.StockIntakeIn
import com.teamterra.stockbridge.core.model.api.StockIntakeOut
import com.teamterra.stockbridge.core.network.auth.StoredSession
import com.teamterra.stockbridge.core.network.auth.asSession
import com.teamterra.stockbridge.core.network.auth.v1
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.core.network.http.safeApiCall
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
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

    private fun path(shopId: String) = "/shops/$shopId/stock-intake"
}
