package com.teamterra.stockbridge.core.data.session

import com.teamterra.stockbridge.core.model.api.OtpRequested
import com.teamterra.stockbridge.core.model.api.SessionOut
import com.teamterra.stockbridge.core.network.ApiEndpoint
import com.teamterra.stockbridge.core.network.auth.AuthApi
import com.teamterra.stockbridge.core.network.auth.StoredSession
import com.teamterra.stockbridge.core.network.auth.TokenStore
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.core.network.http.map
import kotlinx.coroutines.flow.Flow

/** Phone + OTP sign-in. The token is kept only for the server that issued it. */
class SessionRepository(private val authApi: AuthApi, private val tokenStore: TokenStore, private val endpoint: ApiEndpoint) {
    val session: Flow<StoredSession?> = tokenStore.session

    /** The server a new sign-in goes to. Read it once and pass it to both steps. */
    suspend fun signInServer(): String = endpoint.baseUrl().trimEnd('/')

    suspend fun requestOtp(phone: String, baseUrl: String): ApiResult<OtpRequested> = authApi.requestOtp(phone, baseUrl)

    suspend fun verifyOtp(phone: String, code: String, baseUrl: String): ApiResult<StoredSession> =
        authApi.verifyOtp(phone, code, baseUrl).map { out ->
            out.toStored(baseUrl)
        }.also { result ->
            if (result is ApiResult.Ok) tokenStore.save(result.value)
        }

    suspend fun signOut() = tokenStore.clear()

    /** After a server switch: a session issued by another server can't be used here, so it ends. */
    suspend fun endIfNotFrom(baseUrl: String) {
        val current = tokenStore.current() ?: return
        if (current.baseUrl != baseUrl.trimEnd('/')) tokenStore.clear()
    }
}

internal fun SessionOut.toStored(baseUrl: String) = StoredSession(
    token = token,
    expiresAt = expiresAt,
    baseUrl = baseUrl.trimEnd('/'),
    userId = me.user.id,
    role = me.user.role.name,
    shopIds = me.shops.map { it.id },
    routeIds = me.routes.map { it.id },
    simulatedOtp = simulatedOtp
)
