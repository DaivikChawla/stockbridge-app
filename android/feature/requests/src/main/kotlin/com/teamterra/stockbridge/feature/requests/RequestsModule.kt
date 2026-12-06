package com.teamterra.stockbridge.feature.requests

import com.teamterra.stockbridge.core.data.cache.CacheDao
import com.teamterra.stockbridge.core.data.di.ApplicationScope
import com.teamterra.stockbridge.core.data.outbox.Outbox
import com.teamterra.stockbridge.core.data.realtime.EventApplier
import com.teamterra.stockbridge.core.data.realtime.SnapshotLoader
import com.teamterra.stockbridge.core.model.api.Locale
import com.teamterra.stockbridge.core.network.ApiEndpoint
import com.teamterra.stockbridge.core.network.auth.TokenStore
import com.teamterra.stockbridge.core.ui.AppLanguage
import com.teamterra.stockbridge.feature.requests.data.RequestsApi
import com.teamterra.stockbridge.feature.requests.data.RequestsRepository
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
object RequestsModule {
    @Provides
    @Singleton
    fun requestsApi(client: HttpClient, endpoint: ApiEndpoint): RequestsApi = RequestsApi(client, endpoint)

    @Provides
    @Singleton
    fun requestsRepository(
        api: RequestsApi,
        tokens: TokenStore,
        outbox: Outbox,
        cache: CacheDao,
        @ApplicationScope scope: CoroutineScope
    ): RequestsRepository = RequestsRepository(
        api = api,
        tokens = tokens,
        outbox = outbox,
        cache = cache,
        scope = scope,
        locale = { if (AppLanguage.current() == AppLanguage.Hindi) Locale.HI else Locale.EN }
    )

    /** The inbox follows the shop's live stream: `request.*` events are applied before the cursor moves. */
    @Provides
    @IntoSet
    fun requestsApplier(repo: RequestsRepository): EventApplier = repo

    /** A first connect or a resync reads the waiting offers again. */
    @Provides
    @IntoSet
    fun requestsSnapshot(repo: RequestsRepository): SnapshotLoader = repo
}
