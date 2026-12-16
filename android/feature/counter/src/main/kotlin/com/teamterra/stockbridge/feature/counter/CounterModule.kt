package com.teamterra.stockbridge.feature.counter

import android.content.Context
import com.teamterra.stockbridge.core.data.consent.ConsentRepository
import com.teamterra.stockbridge.core.data.di.ApplicationScope
import com.teamterra.stockbridge.core.data.onboarding.CounterMode
import com.teamterra.stockbridge.core.data.onboarding.OnboardingStore
import com.teamterra.stockbridge.core.data.outbox.Outbox
import com.teamterra.stockbridge.core.data.realtime.RealtimeRepository
import com.teamterra.stockbridge.core.model.api.Locale
import com.teamterra.stockbridge.core.network.ApiEndpoint
import com.teamterra.stockbridge.core.network.auth.TokenStore
import com.teamterra.stockbridge.core.network.shop.ShopApi
import com.teamterra.stockbridge.core.ui.AppLanguage
import com.teamterra.stockbridge.feature.counter.data.AlertTicket
import com.teamterra.stockbridge.feature.counter.data.CounterApi
import com.teamterra.stockbridge.feature.counter.data.CounterRepository
import com.teamterra.stockbridge.feature.counter.speech.DeviceSpeechEngine
import com.teamterra.stockbridge.feature.counter.speech.HoldToTalkEngine
import com.teamterra.stockbridge.feature.counter.speech.MicAudioSource
import com.teamterra.stockbridge.feature.counter.speech.SarvamSpeechEngine
import com.teamterra.stockbridge.feature.counter.speech.SpeechEngine
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.ktor.client.HttpClient
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

/** Builds the counter's speech engines for the current language and shop. */
class SpeechEngines
@Inject
constructor(
    @param:ApplicationContext private val context: Context,
    private val client: HttpClient,
    private val tokens: TokenStore
) {
    private val hindi get() = AppLanguage.current() == AppLanguage.Hindi

    /** [mayListen]: checked before every start and restart of the recognizer (task 24). */
    fun device(mayListen: () -> Boolean): SpeechEngine = DeviceSpeechEngine(context, if (hindi) "hi-IN" else "en-IN", mayListen)

    /** Manual's "Say items": one phrase on the device recognizer, opened only through Manual's mic gate. */
    fun holdToTalk(): OneShotEngine = HoldToTalkEngine(context, if (hindi) "hi-IN" else "en-IN")

    /**
     * Bound to [ticket]: the login, user, server and shop the mic's consent was confirmed for.
     * Always sends `"hi"` so Sarvam Saaras v4 runs `hi-IN` + `mode=codemix`, recognizing Hindi, Hinglish,
     * and English kirana counter speech even when the app UI is in English.
     */
    fun sarvam(ticket: AlertTicket): SpeechEngine = SarvamSpeechEngine(
        client,
        tokens,
        ticket.shopId,
        "hi",
        MicAudioSource(context),
        bound = { AlertTicket.of(it) == ticket }
    )
}

@Module
@InstallIn(SingletonComponent::class)
object CounterModule {
    @Provides
    @Singleton
    fun counterApi(client: HttpClient, endpoint: ApiEndpoint): CounterApi = CounterApi(client, endpoint)

    @Provides
    @Singleton
    fun counterRepository(
        api: CounterApi,
        shopApi: ShopApi,
        tokens: TokenStore,
        consents: ConsentRepository,
        outbox: Outbox,
        realtime: RealtimeRepository,
        onboarding: OnboardingStore,
        @ApplicationScope scope: CoroutineScope
    ): CounterRepository = CounterRepository(
        api = api,
        shopApi = shopApi,
        tokens = tokens,
        consents = consents,
        outbox = outbox,
        scope = scope,
        events = realtime.events,
        locale = { if (AppLanguage.current() == AppLanguage.Hindi) Locale.HI else Locale.EN },
        // A preferences read that fails must not end the app (#80 review): the counter is then in Manual.
        mode = onboarding.prefs.map { it.counterMode }.catch { emit(CounterMode.Manual) }
    )
}
