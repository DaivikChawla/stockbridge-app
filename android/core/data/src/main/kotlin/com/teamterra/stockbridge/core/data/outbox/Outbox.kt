package com.teamterra.stockbridge.core.data.outbox

import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.teamterra.stockbridge.core.network.auth.StoredSession
import com.teamterra.stockbridge.core.network.auth.TokenStore
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Where a row belongs: the shop or the route whose session must send it. */
data class OutboxScope(val kind: String, val id: String) {
    companion object {
        fun shop(id: String) = OutboxScope("shop", id)

        fun route(id: String) = OutboxScope("route", id)
    }
}

/**
 * The outbox: a sale, an answer or a delivery confirmation made with no network is saved here and sent on reconnect.
 * Sending happens in-process at once (on enqueue, when the network returns, when the stream goes live) so the
 * owner sees "Sent" within seconds; WorkManager is the backstop when the app is in the background.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class Outbox(
    private val dao: OutboxDao,
    private val sender: OutboxSender,
    private val tokenStore: TokenStore,
    // Looked up when first needed, not at injection time, so WorkManager's Hilt factory is always ready.
    private val workManager: () -> WorkManager?,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis
) {
    private val drainLock = Mutex()

    /** The signed-in session's waiting rows; 0 when nobody is signed in. Rows left by another account don't count. */
    val pendingCount: Flow<Int> =
        tokenStore.session.flatMapLatest { s -> if (s == null) flowOf(0) else dao.pendingCount(s.baseUrl, s.userId) }

    /** One shop's or route's rows, for the signed-in session only. */
    fun observe(scope: OutboxScope): Flow<List<OutboxEntity>> = tokenStore.session.flatMapLatest { s ->
        if (s == null) flowOf(emptyList()) else dao.observe(scope.kind, scope.id, s.baseUrl, s.userId)
    }

    /**
     * Saves a write for the signed-in session. Returns the row id, or null when nobody is signed in. Pass the
     * [idempotencyKey] of an online try that may have reached the server, so the replay can't apply twice.
     */
    suspend fun enqueue(
        kind: OutboxKind,
        path: String,
        bodyJson: String,
        scope: OutboxScope,
        method: String = "POST",
        idempotencyKey: String = UUID.randomUUID().toString()
    ): Long? {
        val session = tokenStore.current() ?: return null
        return enqueueFor(session, kind, path, bodyJson, scope, method, idempotencyKey)
    }

    /**
     * Saves a write for exactly [session] (the login that made it, for example the one a notification was shown
     * to), never whatever session is current by the time this runs. The drain only sends it under that session.
     */
    suspend fun enqueueFor(
        session: StoredSession,
        kind: OutboxKind,
        path: String,
        bodyJson: String,
        scope: OutboxScope,
        method: String = "POST",
        idempotencyKey: String = UUID.randomUUID().toString()
    ): Long {
        val id =
            dao.insert(
                OutboxEntity(
                    baseUrl = session.baseUrl,
                    userId = session.userId,
                    scopeKind = scope.kind,
                    scopeId = scope.id,
                    kind = kind,
                    method = method,
                    path = path,
                    bodyJson = bodyJson,
                    idempotencyKey = idempotencyKey,
                    createdAt = clock()
                )
            )
        // The backstop is queued with the row, so a write saved just before the process dies still goes out.
        scheduleBackground()
        flushNow()
        return id
    }

    /** The waiting row [session] already has for [path], so one answer is never queued twice. */
    suspend fun pendingFor(session: StoredSession, path: String): OutboxEntity? = dao.pendingFor(session.baseUrl, session.userId, path)

    /** The owner has seen a bill that could not be saved: it leaves the phone. */
    suspend fun dismiss(id: Long) = dao.deleteRefused(id)

    /** Tries to send now; if anything is left, schedules the background worker (also called at app start). */
    fun flushNow() {
        scope.launch {
            val result = drainLock.withLock { sender.drain() }
            if (result.retryLater && !result.needsSignIn) scheduleBackground()
        }
    }

    /** Used by the worker. */
    suspend fun drainOnce(): DrainResult = drainLock.withLock { sender.drain() }

    fun scheduleBackground() {
        val manager = workManager() ?: return
        val request =
            OneTimeWorkRequestBuilder<OutboxWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
                .build()
        manager.enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    private companion object {
        const val WORK_NAME = "outbox"
        const val BACKOFF_SECONDS = 10L
    }
}
