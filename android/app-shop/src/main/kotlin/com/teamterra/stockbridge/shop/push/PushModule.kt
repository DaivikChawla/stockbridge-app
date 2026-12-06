package com.teamterra.stockbridge.shop.push

import android.content.Context
import com.teamterra.stockbridge.core.network.auth.TokenStore
import com.teamterra.stockbridge.feature.requests.data.RequestsRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object PushModule {
    @Provides
    @Singleton
    fun notifier(@ApplicationContext context: Context): OfferNotifier = OfferNotifier(context)

    @Provides
    fun pushHandler(tokens: TokenStore, repo: RequestsRepository): PushHandler = PushHandler(tokens, repo::offer, repo::message)

    @Provides
    fun actionHandler(tokens: TokenStore, repo: RequestsRepository): OfferActionHandler =
        OfferActionHandler(tokens) { session, offer, n -> repo.answer(session, offer, n) }
}
