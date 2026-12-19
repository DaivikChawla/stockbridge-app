package com.teamterra.stockbridge.feature.stock.data

import com.teamterra.stockbridge.core.model.api.Locale
import com.teamterra.stockbridge.core.model.api.VoiceStockDraftOut
import com.teamterra.stockbridge.core.model.api.VoiceStockParseIn
import com.teamterra.stockbridge.core.network.auth.StoredSession
import com.teamterra.stockbridge.core.network.auth.asSession
import com.teamterra.stockbridge.core.network.auth.v1
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.core.network.http.safeApiCall
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import javax.inject.Inject

/** Voice-note parsing API for shop stock intake (p78). Never touches Counter/UPI endpoints or writes stock. */
class StockVoiceApi @Inject constructor(private val client: HttpClient) {
    suspend fun available(session: StoredSession, shopId: String): Boolean =
        safeApiCall<Unit> { client.get(session.v1(path(shopId))) { asSession(session) } } is ApiResult.Ok

    suspend fun parse(session: StoredSession, shopId: String, text: String, locale: Locale): ApiResult<VoiceStockDraftOut> = safeApiCall {
        client.post(session.v1("${path(shopId)}/parse")) {
            asSession(session)
            contentType(ContentType.Application.Json)
            setBody(VoiceStockParseIn(text = text, locale = locale))
        }
    }

    private fun path(shopId: String) = "/shops/$shopId/stock-intake/voice"
}
