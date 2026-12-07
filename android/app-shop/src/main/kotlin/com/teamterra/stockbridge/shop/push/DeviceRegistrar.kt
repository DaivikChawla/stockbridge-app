package com.teamterra.stockbridge.shop.push

import android.content.Context
import androidx.core.content.edit
import com.google.firebase.messaging.FirebaseMessaging
import com.teamterra.stockbridge.core.data.di.ApplicationScope
import com.teamterra.stockbridge.core.data.network.NetworkMonitor
import com.teamterra.stockbridge.core.model.api.DeviceOut
import com.teamterra.stockbridge.core.model.api.DeviceRegister
import com.teamterra.stockbridge.core.model.api.Role
import com.teamterra.stockbridge.core.network.auth.StoredSession
import com.teamterra.stockbridge.core.network.auth.TokenStore
import com.teamterra.stockbridge.core.network.http.ApiError
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.core.network.http.safeApiCall
import dagger.hilt.android.qualifiers.ApplicationContext
import io.ktor.client.HttpClient
import io.ktor.client.request.delete
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * This phone's FCM token on the server, for the signed-in login (prompt 13's `/v1/devices`).
 *
 * - Registers after every sign-in and on every new token. Each call is made with that login's own token, never
 *   whatever is current when the request leaves.
 * - On sign-out or another account, deletes the old registration **with the old login** (the server still accepts
 *   it; signing out on the phone doesn't revoke it), and clears every notification it showed.
 * - A registration that failed for want of network is tried again when the network comes back, while the same
 *   login is still signed in (task 24b): a collectLatest on the session cancels it for any other login.
 * - With push off (no Firebase config) it does nothing.
 */
@Singleton
class DeviceRegistrar
@Inject
constructor(
    @param:ApplicationContext private val context: Context,
    private val client: HttpClient,
    private val tokens: TokenStore,
    @param:ApplicationScope private val scope: CoroutineScope,
    private val notifier: OfferNotifier,
    private val network: NetworkMonitor
) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Sign-in and a new FCM token can arrive together: one registration call at a time. */
    private val lock = Mutex()

    fun start() {
        // The session transition itself clears the old login's notifications: its own collector, with nothing slow
        // in it, so it never waits behind a registration or a server call.
        scope.launch { clearOnLoginChange(tokens.session) { notifier.clearAll() } }
        if (!PushSetup.configured) return
        scope.launch {
            var last: StoredSession? = null
            // collectLatest: a new login cancels a registration still running for the old one.
            tokens.session.distinctUntilChanged().collectLatest { now ->
                val before = last
                last = now
                if (before != null && (now == null || identity(now) != identity(before))) {
                    // Deleted with the old login, without holding up the new one.
                    scope.launch { unregister(before) }
                }
                if (now != null && pushed(now)) registerUntilReached(now)
            }
        }
    }

    /** FCM handed this phone a new token. */
    fun onNewToken(token: String) {
        scope.launch { tokens.current()?.takeIf(::pushed)?.let { register(it, token) } }
    }

    /** Registers [session]; with no network, waits for it to come back and tries again (cancelled by a new login). */
    private suspend fun registerUntilReached(session: StoredSession) {
        repeat(MAX_TRIES) {
            val token = fcmToken()
            val r = token?.let { register(session, it) }
            val unreached = r is ApiResult.Failure && (r.error == ApiError.Offline || r.error == ApiError.Timeout)
            if (unreached || token == null) {
                // The next time the phone comes back online, or a minute on if it never dropped (server unreachable).
                withTimeoutOrNull(RETRY_MS) { network.isOnline.dropWhile { it }.first { it } }
            } else {
                return
            }
        }
    }

    private suspend fun register(session: StoredSession, token: String): ApiResult<DeviceOut> = lock.withLock {
        val result =
            safeApiCall<DeviceOut> {
                client.post("${session.baseUrl}/v1/devices") {
                    header(HttpHeaders.Authorization, "Bearer ${session.token}")
                    header(IDEMPOTENCY_KEY, UUID.randomUUID().toString())
                    contentType(ContentType.Application.Json)
                    setBody(DeviceRegister(token = token, app = "shop"))
                }
            }
        if (result is ApiResult.Ok) prefs.edit { putString(key(session), result.value.id) }
        result
    }

    private suspend fun unregister(session: StoredSession) = lock.withLock {
        val id = prefs.getString(key(session), null) ?: return@withLock
        safeApiCall<Unit> {
            client.delete("${session.baseUrl}/v1/devices/$id") {
                header(HttpHeaders.Authorization, "Bearer ${session.token}")
                header(IDEMPOTENCY_KEY, UUID.randomUUID().toString())
            }
        }
        prefs.edit { remove(key(session)) }
    }

    private suspend fun fcmToken(): String? = suspendCancellableCoroutine { cont ->
        FirebaseMessaging.getInstance().token.addOnCompleteListener { task -> cont.resume(if (task.isSuccessful) task.result else null) }
    }

    private fun key(s: StoredSession) = "device:${s.baseUrl}:${s.userId}"

    private companion object {
        const val PREFS = "push"
        const val IDEMPOTENCY_KEY = "Idempotency-Key"
        const val MAX_TRIES = 5
        const val RETRY_MS = 60_000L

        /** The server sends shop pushes to owners and counter helpers (helpers get tap-only notifications). */
        fun pushed(s: StoredSession): Boolean = listOf(Role.SHOP_OWNER, Role.HELPER).any { it.name.equals(s.role, ignoreCase = true) }
    }
}
