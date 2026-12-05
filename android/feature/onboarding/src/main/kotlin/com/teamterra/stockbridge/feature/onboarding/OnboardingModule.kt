package com.teamterra.stockbridge.feature.onboarding

import com.teamterra.stockbridge.core.model.api.Locale
import com.teamterra.stockbridge.core.ui.AppLanguage
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
object OnboardingModule {
    /** Consent is recorded in the language the owner read it in. */
    @Provides
    fun localeSource(): LocaleSource = LocaleSource { if (AppLanguage.current() == AppLanguage.Hindi) Locale.HI else Locale.EN }
}
