package com.teamterra.stockbridge.feature.stock

import com.teamterra.stockbridge.core.data.cache.CacheDao
import com.teamterra.stockbridge.core.data.di.ApplicationScope
import com.teamterra.stockbridge.core.data.outbox.Outbox
import com.teamterra.stockbridge.core.data.realtime.EventApplier
import com.teamterra.stockbridge.core.data.realtime.SnapshotLoader
import com.teamterra.stockbridge.core.network.ApiEndpoint
import com.teamterra.stockbridge.core.network.auth.TokenStore
import com.teamterra.stockbridge.feature.stock.data.StockApi
import com.teamterra.stockbridge.feature.stock.data.StockRepository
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
object StockModule {
    @Provides
    @Singleton
    fun stockApi(client: HttpClient, endpoint: ApiEndpoint): StockApi = StockApi(client, endpoint)

    @Provides
    @Singleton
    fun stockRepository(
        api: StockApi,
        tokens: TokenStore,
        outbox: Outbox,
        cache: CacheDao,
        @ApplicationScope scope: CoroutineScope
    ): StockRepository = StockRepository(api, tokens, outbox, cache, scope)

    /** The shelf follows the shop's live stream: a sale, a count, a move or an offer reads it again. */
    @Provides
    @IntoSet
    fun stockApplier(repo: StockRepository): EventApplier = repo

    @Provides
    @IntoSet
    fun stockSnapshot(repo: StockRepository): SnapshotLoader = repo
}
