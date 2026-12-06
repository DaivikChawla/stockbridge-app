package com.teamterra.stockbridge.feature.books

import com.teamterra.stockbridge.core.network.ApiEndpoint
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.ktor.client.HttpClient
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object BooksModule {
    @Provides
    @Singleton
    fun booksApi(client: HttpClient, endpoint: ApiEndpoint): BooksApi = BooksApi(client, endpoint)
}
