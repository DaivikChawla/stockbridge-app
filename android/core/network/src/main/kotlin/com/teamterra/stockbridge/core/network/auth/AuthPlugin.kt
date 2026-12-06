package com.teamterra.stockbridge.core.network.auth

import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode

class AuthPluginConfig {
    var tokenStore: TokenStore? = null
    var sessionEvents: SessionEvents? = null
}

/**
 * Adds `Authorization: Bearer` to calls that go to the server which issued the token, and reports a 401 so the app
 * asks the user to sign in again. A token is never sent to another host.
 */
val AuthPlugin =
    createClientPlugin("StockbridgeAuth", ::AuthPluginConfig) {
        val store = requireNotNull(pluginConfig.tokenStore) { "tokenStore is required" }
        val events = pluginConfig.sessionEvents
        onRequest { request, _ ->
            if (request.headers.contains(HttpHeaders.Authorization)) return@onRequest
            val session = store.current() ?: return@onRequest
            val target = request.url.buildString()
            val issuer = session.baseUrl.trimEnd('/')
            if (target.startsWith("$issuer/")) {
                request.headers.append(HttpHeaders.Authorization, "Bearer ${session.token}")
            }
        }
        onResponse { response ->
            val sent = response.call.request.headers[HttpHeaders.Authorization]
            if (response.status == HttpStatusCode.Unauthorized && sent != null) {
                events?.signedOut("http_401", sent.removePrefix("Bearer ").trim())
            }
        }
    }
