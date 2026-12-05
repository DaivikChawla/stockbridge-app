package com.teamterra.stockbridge.shop.di

import com.teamterra.stockbridge.core.data.settings.AppDefaults
import com.teamterra.stockbridge.core.data.settings.ThemeMode
import com.teamterra.stockbridge.shop.BuildConfig
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    fun defaults(): AppDefaults = object : AppDefaults {
        override val theme = ThemeMode.System
        override val localUrl = BuildConfig.LOCAL_URL
        override val azureUrl = BuildConfig.AZURE_URL
    }
}
