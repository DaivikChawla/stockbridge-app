package com.teamterra.stockbridge.core.network.auth

import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders

/**
 * Sends a request as [session], not as whoever is signed in when it leaves (task 24, ADR-035): its own bearer, to
 * its own server. [AuthPlugin] leaves a request that already carries `Authorization` alone, so a sign-in that
 * happens while the request is in flight can't lend it the next login's token.
 */
fun HttpRequestBuilder.asSession(session: StoredSession) {
    header(HttpHeaders.Authorization, "Bearer ${session.token}")
}

/** `{baseUrl}/v1{path}` on [session]'s own server. */
fun StoredSession.v1(path: String): String = "${baseUrl.trimEnd('/')}/v1$path"
