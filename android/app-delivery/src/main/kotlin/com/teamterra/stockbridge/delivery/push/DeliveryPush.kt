package com.teamterra.stockbridge.delivery.push

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.teamterra.stockbridge.core.data.di.ApplicationScope
import com.teamterra.stockbridge.core.model.api.DeviceOut
import com.teamterra.stockbridge.core.model.api.DeviceRegister
import com.teamterra.stockbridge.core.network.auth.StoredSession
import com.teamterra.stockbridge.core.network.auth.TokenStore
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.core.network.http.safeApiCall
import com.teamterra.stockbridge.delivery.BuildConfig
import com.teamterra.stockbridge.delivery.MainActivity
import com.teamterra.stockbridge.delivery.R
import com.teamterra.stockbridge.feature.route.data.RouteRepository
import dagger.hilt.android.AndroidEntryPoint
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
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Push for the delivery app (task 26), on the same rules as the shop app (task 22, ADR-029):
 * - Firebase starts by hand from the git-ignored google-services.json; with no file push is off and nothing here runs.
 * - The phone's FCM token is registered for the signed-in **delivery partner** only, with that login's own token, and
 *   deleted with the old login on sign-out or another account. A sign-out clears every notification it showed.
 * - A push is shown only when it is for the login signed in now ([RoutePush.shows]). It carries ids only; the app
 *   reads the route over the API.
 */
object DeliveryPushSetup {
    @Volatile var configured: Boolean = false
        private set

    fun init(context: Context) {
        if (BuildConfig.FIREBASE_APP_ID.isBlank()) return
        if (FirebaseApp.getApps(context).isEmpty()) {
            val options =
                FirebaseOptions
                    .Builder()
                    .setApplicationId(BuildConfig.FIREBASE_APP_ID)
                    .setApiKey(BuildConfig.FIREBASE_API_KEY)
                    .setProjectId(BuildConfig.FIREBASE_PROJECT_ID)
                    .setGcmSenderId(BuildConfig.FIREBASE_SENDER_ID)
                    .build()
            FirebaseApp.initializeApp(context, options)
        }
        configured = true
    }
}

/** Which pushes this app shows. Pure, so it is unit tested. */
object RoutePush {
    private const val ROUTE_UPDATED = "route.updated"

    /** A route change for the delivery partner signed in now, on their route; anything else is dropped. */
    fun shows(data: Map<String, String>, session: StoredSession?): Boolean = session != null &&
        RouteRepository.isDriver(session) &&
        data["type"] == ROUTE_UPDATED &&
        data["user_id"] == session.userId &&
        data["route_id"] in session.routeIds
}

@Singleton
class RouteNotifier
@Inject
constructor(@param:ApplicationContext private val context: Context) {
    private val lock = Mutex()

    /** Posting and clearing take turns, so a sign-out's clear can't run between the login check and the post. */
    suspend fun posting(block: suspend () -> Unit) = lock.withLock { block() }

    fun showRouteChanged() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val manager = NotificationManagerCompat.from(context)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.push_channel_route), NotificationManager.IMPORTANCE_HIGH)
        )
        val open =
            PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        val n =
            NotificationCompat
                .Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_launcher_monochrome)
                .setContentTitle(context.getString(R.string.push_route_title))
                .setContentText(context.getString(R.string.push_route_body))
                .setContentIntent(open)
                .setAutoCancel(true)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .build()
        // One notification per route change: a newer one replaces it.
        manager.notify(ROUTE_ID, n)
    }

    suspend fun clearAll() = posting { NotificationManagerCompat.from(context).cancelAll() }

    private companion object {
        const val CHANNEL = "route"
        const val ROUTE_ID = 26
    }
}

@Singleton
class DeliveryDeviceRegistrar
@Inject
constructor(
    @param:ApplicationContext private val context: Context,
    private val client: HttpClient,
    private val tokens: TokenStore,
    @param:ApplicationScope private val scope: CoroutineScope,
    private val notifier: RouteNotifier
) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val lock = Mutex()

    fun start() {
        scope.launch {
            var last: StoredSession? = null
            tokens.session.distinctUntilChanged().collectLatest { now ->
                val before = last
                last = now
                if (before != null && (now == null || identity(now) != identity(before))) {
                    notifier.clearAll()
                    // In order and not cancelled by the next login: a late cleanup must never delete a fresh registration.
                    if (DeliveryPushSetup.configured) withContext(NonCancellable) { unregister(before) }
                }
                val driver = now?.takeIf { DeliveryPushSetup.configured && RouteRepository.isDriver(it) }
                if (driver != null) fcmToken()?.let { register(driver, it) }
            }
        }
    }

    fun onNewToken(token: String) {
        scope.launch { tokens.current()?.takeIf(RouteRepository::isDriver)?.let { register(it, token) } }
    }

    private suspend fun register(session: StoredSession, token: String) = lock.withLock {
        // Still this login? A token refresh can race a sign-out.
        if (tokens.current()?.let { it.userId == session.userId && it.token == session.token } != true) return@withLock
        val result =
            safeApiCall<DeviceOut> {
                client.post("${session.baseUrl}/v1/devices") {
                    header(HttpHeaders.Authorization, "Bearer ${session.token}")
                    header(IDEMPOTENCY_KEY, UUID.randomUUID().toString())
                    contentType(ContentType.Application.Json)
                    setBody(DeviceRegister(token = token, app = "delivery"))
                }
            }
        if (result is ApiResult.Ok) prefs.edit { putString(key(session), result.value.id) }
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

    private fun identity(s: StoredSession) = Triple(s.baseUrl, s.userId, s.routeIds)

    private companion object {
        const val PREFS = "push"
        const val IDEMPOTENCY_KEY = "Idempotency-Key"
    }
}

/** FCM for the delivery app: data-only messages (ids only). Shown only for the delivery partner signed in now. */
@AndroidEntryPoint
class DeliveryMessagingService : FirebaseMessagingService() {
    @Inject lateinit var tokens: TokenStore

    @Inject lateinit var notifier: RouteNotifier

    @Inject lateinit var registrar: DeliveryDeviceRegistrar

    override fun onNewToken(token: String) = registrar.onNewToken(token)

    override fun onMessageReceived(message: RemoteMessage) {
        runBlocking {
            // Checked under the notifier's lock, so a sign-out's clear can't slip in between the check and the post.
            notifier.posting { if (RoutePush.shows(message.data, tokens.current())) notifier.showRouteChanged() }
        }
    }
}
