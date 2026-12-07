package com.teamterra.stockbridge.feature.route

import com.teamterra.stockbridge.core.data.cache.CacheDao
import com.teamterra.stockbridge.core.data.di.ApplicationScope
import com.teamterra.stockbridge.core.data.outbox.Outbox
import com.teamterra.stockbridge.core.data.realtime.EventApplier
import com.teamterra.stockbridge.core.data.realtime.SnapshotLoader
import com.teamterra.stockbridge.core.network.ApiEndpoint
import com.teamterra.stockbridge.core.network.auth.TokenStore
import com.teamterra.stockbridge.feature.route.data.RouteApi
import com.teamterra.stockbridge.feature.route.data.RouteRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import io.ktor.client.HttpClient
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope

@Module
@InstallIn(SingletonComponent::class)
object RouteModule {
    @Provides
    @Singleton
    fun routeApi(client: HttpClient, endpoint: ApiEndpoint): RouteApi = RouteApi(client, endpoint)

    @Provides
    @Singleton
    fun routeRepository(
        api: RouteApi,
        tokens: TokenStore,
        cache: CacheDao,
        @ApplicationScope scope: CoroutineScope,
        outbox: Outbox
    ): RouteRepository = RouteRepository(api, tokens, cache, scope, outbox)

    /** The day follows the route's live stream: a changed plan or stop is read again before the cursor moves. */
    @Provides
    @IntoSet
    fun routeApplier(repo: RouteRepository): EventApplier = repo

    /** A first connect or a resync reads the plan again. */
    @Provides
    @IntoSet
    fun routeSnapshot(repo: RouteRepository): SnapshotLoader = repo
}
