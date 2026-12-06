package com.teamterra.stockbridge.feature.route.data

import com.teamterra.stockbridge.core.model.api.DeliveryPlanOut
import com.teamterra.stockbridge.core.network.ApiEndpoint
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.core.network.http.safeApiCall
import io.ktor.client.HttpClient
import io.ktor.client.request.get

/** The driver's day (task 25): the latest route plan with shop names, places, batches and papers. No prices. */
class RouteApi(private val client: HttpClient, private val endpoint: ApiEndpoint) {
    /** 404 means there is no plan yet for the next van day (or the route is not this login's). */
    suspend fun deliveryPlan(routeId: String): ApiResult<DeliveryPlanOut> = safeApiCall {
        client.get("${endpoint.baseUrl().trimEnd('/')}/v1/routes/$routeId/delivery-plan")
    }
}
