package com.teamterra.stockbridge.core.network.di

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import com.teamterra.stockbridge.core.network.ApiEndpoint
import com.teamterra.stockbridge.core.network.StockbridgeJson
import com.teamterra.stockbridge.core.network.auth.AuthApi
import com.teamterra.stockbridge.core.network.auth.AuthPlugin
import com.teamterra.stockbridge.core.network.auth.KeystoreTokenStore
import com.teamterra.stockbridge.core.network.auth.SessionEvents
import com.teamterra.stockbridge.core.network.auth.TokenStore
import com.teamterra.stockbridge.core.network.realtime.CursorStore
import com.teamterra.stockbridge.core.network.realtime.DataStoreCursorStore
import com.teamterra.stockbridge.core.network.realtime.EventStream
import com.teamterra.stockbridge.core.network.shop.ShopApi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.serialization.kotlinx.json.json
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    @Provides
    @Singleton
    fun sessionEvents(): SessionEvents = SessionEvents()

    @Provides
    @Singleton
    fun tokenStore(@ApplicationContext context: Context): TokenStore =
        KeystoreTokenStore(PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("session") })

    @Provides
    @Singleton
    fun cursorStore(@ApplicationContext context: Context): CursorStore =
        DataStoreCursorStore(PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("stream_cursors") })

    @Provides
    @Singleton
    fun httpClient(tokenStore: TokenStore, sessionEvents: SessionEvents): HttpClient = stockbridgeHttpClient(tokenStore, sessionEvents)

    @Provides
    @Singleton
    fun authApi(client: HttpClient, endpoint: ApiEndpoint): AuthApi = AuthApi(client, endpoint)

    @Provides
    @Singleton
    fun shopApi(client: HttpClient, endpoint: ApiEndpoint): ShopApi = ShopApi(client, endpoint)

    @Provides
    @Singleton
    fun eventStream(client: HttpClient, tokenStore: TokenStore, cursorStore: CursorStore, sessionEvents: SessionEvents): EventStream =
        EventStream(client, tokenStore, cursorStore, sessionEvents)
}

/** The app's Ktor client: OkHttp, JSON, WebSockets, the bearer token, and timeouts. Tests build their own. */
fun stockbridgeHttpClient(
    tokenStore: TokenStore,
    sessionEvents: SessionEvents?,
    connectTimeoutMs: Long = CONNECT_MS,
    requestTimeoutMs: Long = REQUEST_MS
): HttpClient = HttpClient(OkHttp) {
    expectSuccess = false
    engine {
        config {
            // WebSocket-level pings keep NAT and proxies from dropping a quiet stream between server pings.
            pingInterval(PING_SECONDS, TimeUnit.SECONDS)
        }
    }
    install(HttpTimeout) {
        connectTimeoutMillis = connectTimeoutMs
        requestTimeoutMillis = requestTimeoutMs
    }
    install(ContentNegotiation) { json(StockbridgeJson) }
    install(WebSockets)
    install(AuthPlugin) {
        this.tokenStore = tokenStore
        this.sessionEvents = sessionEvents
    }
}

private const val PING_SECONDS = 20L
private const val CONNECT_MS = 10_000L
private const val REQUEST_MS = 20_000L
