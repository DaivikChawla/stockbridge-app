package com.teamterra.stockbridge.core.data.outbox

import com.teamterra.stockbridge.core.network.auth.StoredSession
import com.teamterra.stockbridge.core.network.auth.TokenStore
import com.teamterra.stockbridge.core.network.http.ApiError
import com.teamterra.stockbridge.core.network.http.ApiResult

/**
 * Sends one outbox row with its own `Idempotency-Key`, using exactly the [session] the drain checked (its token and
 * server), never whatever session happens to be current when the request goes out.
 */
fun interface OutboxTransport {
    suspend fun send(row: OutboxEntity, session: StoredSession): ApiResult<Unit>
}

/** What a drain did. [retryLater] means rows are still pending because of the network or the server. */
data class DrainResult(val sent: Int, val retryLater: Boolean, val needsSignIn: Boolean = false)

/**
 * Sends the signed-in session's pending rows, oldest first, in order per kind (ARCHITECTURE section 7):
 * - 2xx: sent. The server returns the stored response if this key already ran, so a retry never doubles a write.
 * - 409 `request_closed`: rejected; the inbox will say "This offer changed".
 * - 409 `not_waiting` or `payment_used`: an earlier try (a lost answer, another phone) already did it; counted as sent.
 * - 409 `idempotency_in_progress` or `route_changed`, 408, 429, 5xx: this kind waits and retries later.
 * - 422 `idempotency_mismatch` and any other 4xx: failed for good; retrying can't fix it.
 * - Offline or timeout: everything waits. 401: everything waits for sign-in.
 *
 * Before every send it checks that the same session is still signed in; if another account signed in meanwhile,
 * the drain stops, so a row never goes out under someone else's token.
 */
class OutboxSender(
    private val dao: OutboxDao,
    private val transport: OutboxTransport,
    private val tokenStore: TokenStore,
    private val clock: () -> Long = System::currentTimeMillis
) {
    suspend fun drain(): DrainResult {
        val session = tokenStore.current() ?: return DrainResult(sent = 0, retryLater = false, needsSignIn = true)
        val rows = dao.pending(session.baseUrl, session.userId)
        var sent = 0
        var retryLater = false
        val blockedKinds = mutableSetOf<OutboxKind>()
        for (row in rows) {
            if (row.kind in blockedKinds) continue
            if (tokenStore.current() != session) return DrainResult(sent, retryLater = true)
            val attempts = row.attempts + 1
            when (val outcome = classify(transport.send(row, session))) {
                Outcome.Sent -> {
                    dao.update(row.id, OutboxState.Sent, attempts, null, clock())
                    dao.clearBody(row.id)
                    sent++
                }

                is Outcome.Final -> dao.update(row.id, outcome.state, attempts, outcome.code, clock())

                is Outcome.RetryKind -> {
                    dao.update(row.id, OutboxState.Pending, attempts, outcome.code, clock())
                    blockedKinds += row.kind
                    retryLater = true
                }

                is Outcome.RetryAll -> {
                    dao.update(row.id, OutboxState.Pending, attempts, outcome.code, clock())
                    return DrainResult(sent, retryLater = true, needsSignIn = outcome.signIn)
                }
            }
        }
        return DrainResult(sent, retryLater)
    }

    private sealed interface Outcome {
        data object Sent : Outcome

        data class Final(val state: OutboxState, val code: String) : Outcome

        data class RetryKind(val code: String) : Outcome

        data class RetryAll(val code: String, val signIn: Boolean = false) : Outcome
    }

    private fun classify(result: ApiResult<Unit>): Outcome = when (result) {
        is ApiResult.Ok -> Outcome.Sent

        is ApiResult.Failure ->
            when (val e = result.error) {
                ApiError.Offline -> Outcome.RetryAll("offline")
                ApiError.Timeout -> Outcome.RetryAll("timeout")
                is ApiError.Unauthorized -> Outcome.RetryAll("unauthorized", signIn = true)
                is ApiError.Http -> classifyHttp(e)
                is ApiError.Decode -> Outcome.Final(OutboxState.Failed, "decode")
                is ApiError.Unknown -> Outcome.RetryKind("unknown")
            }
    }

    private fun classifyHttp(e: ApiError.Http): Outcome {
        val code = e.code ?: "http_${e.status}"
        return when {
            e.status == CONFLICT && e.code == "request_closed" -> Outcome.Final(OutboxState.Rejected, code)
            e.status == CONFLICT && e.code in ALREADY_DONE -> Outcome.Sent
            e.status == CONFLICT && e.code in RETRY_CODES -> Outcome.RetryKind(code)
            e.status == REQUEST_TIMEOUT || e.status == TOO_MANY || e.status >= SERVER_ERROR -> Outcome.RetryKind(code)
            else -> Outcome.Final(OutboxState.Failed, code)
        }
    }

    private companion object {
        const val REQUEST_TIMEOUT = 408
        const val CONFLICT = 409
        const val TOO_MANY = 429
        const val SERVER_ERROR = 500
        val ALREADY_DONE = setOf("not_waiting", "payment_used")
        val RETRY_CODES = setOf("idempotency_in_progress", "route_changed")
    }
}
