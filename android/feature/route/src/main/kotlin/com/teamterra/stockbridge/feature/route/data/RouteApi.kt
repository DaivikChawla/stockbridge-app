package com.teamterra.stockbridge.feature.route.data

import com.teamterra.stockbridge.core.model.api.DeliveryPlanOut
import com.teamterra.stockbridge.core.model.api.StopCount
import com.teamterra.stockbridge.core.model.api.StopCountOut
import com.teamterra.stockbridge.core.model.api.StopFail
import com.teamterra.stockbridge.core.model.api.StopFailOut
import com.teamterra.stockbridge.core.model.api.StopOwnerAnswer
import com.teamterra.stockbridge.core.model.api.StopOwnerAnswerOut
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

/**
 * The driver's day (task 25) and the hand-over at a stop (task 26). Every write carries an `Idempotency-Key` made once
 * per action, so a retry or the outbox's replay never counts twice. No prices anywhere.
 */
class RouteApi(private val client: HttpClient, private val endpoint: ApiEndpoint) {
    private suspend fun url(path: String) = "${endpoint.baseUrl().trimEnd('/')}/v1$path"

    /** 404 means there is no plan yet for the next van day (or the route is not this login's). */
    suspend fun deliveryPlan(routeId: String): ApiResult<DeliveryPlanOut> =
        safeApiCall { client.get(url("/routes/$routeId/delivery-plan")) }

    /** The count at a stop; it waits for the owner. */
    suspend fun count(stopId: String, body: StopCount, key: String): ApiResult<StopCountOut> = safeApiCall {
        client.post(url(countPath(stopId))) {
            header(IDEMPOTENCY_KEY, key)
            contentType(ContentType.Application.Json)
            setBody(body)
        }
    }

    /** The four digits the owner read out, for the count [submissionId] (409 `count_changed` if it was replaced). */
    suspend fun ownerCode(stopId: String, submissionId: String, code: String, key: String): ApiResult<StopOwnerAnswerOut> = safeApiCall {
        client.post(url("/stops/$stopId/owner-answer")) {
            header(IDEMPOTENCY_KEY, key)
            contentType(ContentType.Application.Json)
            setBody(StopOwnerAnswer(accept = true, submissionId = submissionId, code = code))
        }
    }

    /** The van could not finish the stop: shop closed, owner away, or the owner refused the count. */
    suspend fun fail(stopId: String, reason: String, key: String): ApiResult<StopFailOut> = safeApiCall {
        client.post(url("/stops/$stopId/fail")) {
            header(IDEMPOTENCY_KEY, key)
            contentType(ContentType.Application.Json)
            setBody(StopFail(reason = reason))
        }
    }

    companion object {
        private const val IDEMPOTENCY_KEY = "Idempotency-Key"

        fun countPath(stopId: String) = "/stops/$stopId/count"

        fun outboxCountPath(stopId: String) = "/v1${countPath(stopId)}"

        /** The stop id inside a queued count's path, or null for another endpoint. */
        fun stopOfCountPath(path: String): String? = COUNT.matchEntire(path)?.groupValues?.get(1)

        private val COUNT = Regex("/v1/stops/([^/]+)/count")
    }
}
