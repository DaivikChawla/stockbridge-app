package com.teamterra.stockbridge.core.network.auth

import com.teamterra.stockbridge.core.model.api.Me
import com.teamterra.stockbridge.core.model.api.OtpRequest
import com.teamterra.stockbridge.core.model.api.OtpRequested
import com.teamterra.stockbridge.core.model.api.OtpVerify
import com.teamterra.stockbridge.core.model.api.SessionOut
import com.teamterra.stockbridge.core.network.ApiEndpoint
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.core.network.http.safeApiCall
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType

/**
 * Phone + OTP sign-in (simulated in demo mode: a fixed code, and the screen says "Simulated OTP").
 * Both steps take the server explicitly, so a server switch between them can't split one sign-in across two.
 */
class AuthApi(private val client: HttpClient, private val endpoint: ApiEndpoint) {
    suspend fun requestOtp(phone: String, baseUrl: String): ApiResult<OtpRequested> = safeApiCall {
        client.post("$baseUrl/v1/auth/otp/request") {
            contentType(ContentType.Application.Json)
            setBody(OtpRequest(phone))
        }
    }

    suspend fun verifyOtp(phone: String, code: String, baseUrl: String): ApiResult<SessionOut> = safeApiCall {
        client.post("$baseUrl/v1/auth/otp/verify") {
            contentType(ContentType.Application.Json)
            setBody(OtpVerify(phone, code))
        }
    }

    suspend fun me(): ApiResult<Me> = safeApiCall { client.get("${endpoint.baseUrl()}/v1/me") }
}
