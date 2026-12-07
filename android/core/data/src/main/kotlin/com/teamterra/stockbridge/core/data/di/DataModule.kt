package com.teamterra.stockbridge.core.data.di

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import androidx.work.WorkManager
import com.teamterra.stockbridge.core.data.StockbridgeDatabase
import com.teamterra.stockbridge.core.data.cache.CacheDao
import com.teamterra.stockbridge.core.data.consent.ApiConsentRepository
import com.teamterra.stockbridge.core.data.consent.ConsentEventApplier
import com.teamterra.stockbridge.core.data.consent.ConsentRepository
import com.teamterra.stockbridge.core.data.network.NetworkMonitor
import com.teamterra.stockbridge.core.data.onboarding.DataStoreOnboardingStore
import com.teamterra.stockbridge.core.data.onboarding.OnboardingStore
import com.teamterra.stockbridge.core.data.outbox.KtorOutboxTransport
import com.teamterra.stockbridge.core.data.outbox.Outbox
import com.teamterra.stockbridge.core.data.outbox.OutboxDao
import com.teamterra.stockbridge.core.data.outbox.OutboxSender
import com.teamterra.stockbridge.core.data.realtime.EventApplier
import com.teamterra.stockbridge.core.data.realtime.EventLog
import com.teamterra.stockbridge.core.data.realtime.RealtimeRepository
import com.teamterra.stockbridge.core.data.realtime.SnapshotLoader
import com.teamterra.stockbridge.core.data.session.SessionRepository
import com.teamterra.stockbridge.core.data.session.Sessions
import com.teamterra.stockbridge.core.data.settings.AppDefaults
import com.teamterra.stockbridge.core.data.settings.SettingsRepository
import com.teamterra.stockbridge.core.data.setup.ApiShopSetupRepository
import com.teamterra.stockbridge.core.data.setup.ShopSetupRepository
import com.teamterra.stockbridge.core.network.ApiEndpoint
import com.teamterra.stockbridge.core.network.auth.AuthApi
import com.teamterra.stockbridge.core.network.auth.SessionEvents
import com.teamterra.stockbridge.core.network.auth.TokenStore
import com.teamterra.stockbridge.core.network.realtime.EventStream
import com.teamterra.stockbridge.core.network.shop.ShopApi
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import dagger.multibindings.Multibinds
import io.ktor.client.HttpClient
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** A scope that lives as long as the process, for work that must outlive a screen (outbox, live stream). */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope

@Module
@InstallIn(SingletonComponent::class)
abstract class DataBindings {
    @Binds
    abstract fun apiEndpoint(settings: SettingsRepository): ApiEndpoint

    /** Feature modules add their snapshot loaders to this set. */
    @Multibinds
    abstract fun snapshotLoaders(): Set<SnapshotLoader>

    /** Feature modules add the code that writes live events to Room. */
    @Multibinds
    abstract fun eventAppliers(): Set<EventApplier>
}

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides
    @Singleton
    @ApplicationScope
    fun applicationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Provides
    @Singleton
    fun settings(@ApplicationContext context: Context, defaults: AppDefaults): SettingsRepository =
        SettingsRepository(PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("settings") }, defaults)

    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): StockbridgeDatabase =
        Room.databaseBuilder(context, StockbridgeDatabase::class.java, "stockbridge.db").build()

    @Provides
    fun outboxDao(db: StockbridgeDatabase): OutboxDao = db.outbox()

    @Provides
    fun cacheDao(db: StockbridgeDatabase): CacheDao = db.cache()

    @Provides
    @Singleton
    fun networkMonitor(@ApplicationContext context: Context): NetworkMonitor = NetworkMonitor(context)

    @Provides
    @Singleton
    fun outbox(
        @ApplicationContext context: Context,
        dao: OutboxDao,
        client: HttpClient,
        tokenStore: TokenStore,
        @ApplicationScope scope: CoroutineScope
    ): Outbox = Outbox(
        dao = dao,
        sender = OutboxSender(dao, KtorOutboxTransport(client), tokenStore),
        tokenStore = tokenStore,
        workManager = { WorkManager.getInstance(context) },
        scope = scope
    )

    @Provides
    @Singleton
    fun realtime(
        stream: EventStream,
        tokenStore: TokenStore,
        outbox: Outbox,
        cache: CacheDao,
        networkMonitor: NetworkMonitor,
        loaders: Set<@JvmSuppressWildcards SnapshotLoader>,
        appliers: Set<@JvmSuppressWildcards EventApplier>,
        sessionEvents: SessionEvents,
        @ApplicationScope scope: CoroutineScope
    ): RealtimeRepository = RealtimeRepository(
        stream = stream,
        tokenStore = tokenStore,
        outbox = outbox,
        cache = cache,
        networkMonitor = networkMonitor,
        snapshotLoaders = loaders,
        eventAppliers = appliers,
        sessionEvents = sessionEvents,
        scope = scope,
        log = EventLog()
    )

    @Provides
    @Singleton
    fun sessions(
        authApi: AuthApi,
        tokenStore: TokenStore,
        endpoint: ApiEndpoint,
        beforeSignOut: Set<@JvmSuppressWildcards com.teamterra.stockbridge.core.data.session.SignOutStep>
    ): SessionRepository = SessionRepository(authApi, tokenStore, endpoint, beforeSignOut)

    @Provides
    @Singleton
    fun sessionsApi(repo: SessionRepository): Sessions = repo

    @Provides
    @Singleton
    fun consents(api: ShopApi, tokenStore: TokenStore, @ApplicationScope scope: CoroutineScope): ConsentRepository =
        ApiConsentRepository(api).also { repo ->
            // Any end of the session (sign-out, hand-off, a 401 anywhere) forgets the shop's consents.
            scope.launch { tokenStore.session.map { it == null }.distinctUntilChanged().filter { it }.collect { repo.clear() } }
        }

    @Provides
    @IntoSet
    fun consentApplier(consents: ConsentRepository): EventApplier = ConsentEventApplier(consents)

    @Provides
    @Singleton
    fun onboardingStore(@ApplicationContext context: Context): OnboardingStore =
        DataStoreOnboardingStore(PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("onboarding") })

    @Provides
    @Singleton
    fun shopSetup(api: ShopApi): ShopSetupRepository = ApiShopSetupRepository(api)
}
