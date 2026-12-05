package com.teamterra.stockbridge.core.data.outbox

import com.teamterra.stockbridge.core.network.auth.StoredSession
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.core.network.http.safeApiCall
import io.ktor.client.HttpClient
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType

/** Sends the stored body as-is to the row's own server, with its stored key and the checked session's token. */
class KtorOutboxTransport(private val client: HttpClient) : OutboxTransport {
    override suspend fun send(row: OutboxEntity, session: StoredSession): ApiResult<Unit> = safeApiCall {
        client.request("${row.baseUrl}${row.path}") {
            method = HttpMethod.parse(row.method)
            // The drain's own session, set explicitly; the auth plugin leaves an existing header alone.
            bearerAuth(session.token)
            header("Idempotency-Key", row.idempotencyKey)
            contentType(ContentType.Application.Json)
            setBody(row.bodyJson)
        }
    }
}
