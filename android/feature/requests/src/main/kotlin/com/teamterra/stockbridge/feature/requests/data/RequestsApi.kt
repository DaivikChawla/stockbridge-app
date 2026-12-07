package com.teamterra.stockbridge.feature.requests.data

import com.teamterra.stockbridge.core.model.api.DocumentPage
import com.teamterra.stockbridge.core.model.api.Locale
import com.teamterra.stockbridge.core.model.api.MessageOut
import com.teamterra.stockbridge.core.model.api.RequestOut
import com.teamterra.stockbridge.core.model.api.RequestPage
import com.teamterra.stockbridge.core.model.api.StopOwnerAnswer
import com.teamterra.stockbridge.core.model.api.StopOwnerAnswerOut
import com.teamterra.stockbridge.core.model.api.WaitingCountPage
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
 * The shop's offers from the agent (prompts 15, 16 and 22). Answers are not sent from here: they go through the
 * outbox with their own `Idempotency-Key` ([answerPath]), so a tap with no network is never lost.
 */
class RequestsApi(private val client: HttpClient, private val endpoint: ApiEndpoint) {
    private suspend fun url(path: String) = "${endpoint.baseUrl().trimEnd('/')}/v1$path"

    /** Waiting offers, or with [all] every offer (newest first, at most 100: "Recent offers"). */
    suspend fun list(shopId: String, all: Boolean = false): ApiResult<RequestPage> = safeApiCall {
        client.get(url("/shops/$shopId/requests")) { if (all) parameter("status", "all") }
    }

    suspend fun one(requestId: String): ApiResult<RequestOut> = safeApiCall { client.get(url("/requests/$requestId")) }

    /** The offer in words, in [locale], from its stored numbers only (what Listen reads and the notification shows). */
    suspend fun message(requestId: String, locale: Locale): ApiResult<MessageOut> = safeApiCall {
        client.get(url("/requests/$requestId/message")) { parameter("locale", if (locale == Locale.HI) "hi" else "en") }
    }

    /** The shop's own drafts (credit notes, invoices, clearance bills). */
    suspend fun documents(shopId: String): ApiResult<DocumentPage> = safeApiCall {
        client.get(url("/documents")) { parameter("shop_id", shopId) }
    }

    /** The driver's counts at this shop waiting for the owner's tap, with the code to read out (task 26). */
    suspend fun waitingCounts(shopId: String): ApiResult<WaitingCountPage> = safeApiCall { client.get(url("/shops/$shopId/deliveries")) }

    /**
     * The owner's Confirm or Not right on the count [submissionId], the one the screen showed (409 `count_changed`
     * after a recount). Sent now, never queued: the driver is waiting at the door.
     */
    suspend fun answerCount(stopId: String, submissionId: String, accept: Boolean, key: String): ApiResult<StopOwnerAnswerOut> =
        safeApiCall {
            client.post(url("/stops/$stopId/owner-answer")) {
                header("Idempotency-Key", key)
                contentType(ContentType.Application.Json)
                setBody(StopOwnerAnswer(accept = accept, submissionId = submissionId))
            }
        }

    /** One draft's PDF bytes. */
    suspend fun pdf(documentId: String): ApiResult<ByteArray> = safeApiCall { client.get(url("/documents/$documentId/pdf")) }

    companion object {
        fun answerPath(requestId: String) = "/v1/requests/$requestId/answer"

        /** The request id inside an answer row's path, or null for another endpoint. */
        fun requestOf(path: String): String? = ANSWER.matchEntire(path)?.groupValues?.get(1)

        private val ANSWER = Regex("/v1/requests/([^/]+)/answer")
    }
}
