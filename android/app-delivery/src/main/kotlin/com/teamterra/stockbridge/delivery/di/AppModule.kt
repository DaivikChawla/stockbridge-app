package com.teamterra.stockbridge.delivery.di

import com.teamterra.stockbridge.core.data.settings.AppDefaults
import com.teamterra.stockbridge.core.data.settings.ThemeMode
import com.teamterra.stockbridge.delivery.BuildConfig
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    /** The delivery app starts in light theme: it is used outdoors in sunlight. */
    @Provides
    fun defaults(): AppDefaults = object : AppDefaults {
        override val theme = ThemeMode.Light
        override val localUrl = BuildConfig.LOCAL_URL
        override val azureUrl = BuildConfig.AZURE_URL
    }
}
