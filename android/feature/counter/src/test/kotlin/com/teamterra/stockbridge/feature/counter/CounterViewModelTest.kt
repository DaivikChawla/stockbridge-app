package com.teamterra.stockbridge.feature.counter

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.teamterra.stockbridge.core.data.consent.ConsentRecord
import com.teamterra.stockbridge.core.data.consent.ConsentRepository
import com.teamterra.stockbridge.core.data.consent.ConsentState
import com.teamterra.stockbridge.core.data.onboarding.CounterMode
import com.teamterra.stockbridge.core.data.onboarding.OnboardingPrefs
import com.teamterra.stockbridge.core.data.onboarding.OnboardingStore
import com.teamterra.stockbridge.core.data.onboarding.SpeechEngineChoice
import com.teamterra.stockbridge.core.data.outbox.Outbox
import com.teamterra.stockbridge.core.data.outbox.OutboxDao
import com.teamterra.stockbridge.core.data.outbox.OutboxEntity
import com.teamterra.stockbridge.core.data.outbox.OutboxSender
import com.teamterra.stockbridge.core.data.outbox.OutboxState
import com.teamterra.stockbridge.core.data.settings.AppDefaults
import com.teamterra.stockbridge.core.data.settings.SettingsRepository
import com.teamterra.stockbridge.core.data.settings.ThemeMode
import com.teamterra.stockbridge.core.model.api.ConsentKind
import com.teamterra.stockbridge.core.model.api.EventOut
import com.teamterra.stockbridge.core.model.api.Locale
import com.teamterra.stockbridge.core.network.ApiEndpoint
import com.teamterra.stockbridge.core.network.http.ApiError
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.core.network.shop.ShopApi
import com.teamterra.stockbridge.core.testing.FakeTokenStore
import com.teamterra.stockbridge.feature.counter.data.CounterApi
import com.teamterra.stockbridge.feature.counter.data.CounterRepository
import com.teamterra.stockbridge.feature.counter.speech.ListenStatus
import com.teamterra.stockbridge.feature.counter.speech.StopReason
import com.teamterra.stockbridge.feature.counter.ui.CounterViewModel
import com.teamterra.stockbridge.feature.counter.ui.shouldAutoStart
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The owner's Stop reaches the screen's state, and the screen then never starts listening by itself (parent review). */
@OptIn(ExperimentalCoroutinesApi::class)
class CounterViewModelTest {
    @get:Rule val folder = TemporaryFolder()

    @Before
    fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun reset() = Dispatchers.resetMain()

    private object NoDao : OutboxDao {
        override suspend fun insert(row: OutboxEntity) = 0L

        override suspend fun pending(baseUrl: String, userId: String) = emptyList<OutboxEntity>()

        override suspend fun update(id: Long, state: OutboxState, attempts: Int, errorCode: String?, now: Long) = Unit

        override suspend fun finish(id: Long, state: OutboxState, attempts: Int, errorCode: String?, body: String, now: Long) = Unit

        override fun observe(scopeKind: String, scopeId: String, baseUrl: String, userId: String): Flow<List<OutboxEntity>> =
            flowOf(emptyList())

        override fun pendingCount(baseUrl: String, userId: String): Flow<Int> = flowOf(0)

        override suspend fun pendingFor(baseUrl: String, userId: String, path: String): OutboxEntity? = null

        override suspend fun deleteRefused(id: Long) = Unit

        override suspend fun deleteSentBefore(before: Long) = Unit
    }

    private object Live : ConsentRepository {
        private val r = ConsentRecord(ConsentKind.MICROPHONE, "c", "2026-12-05T09:00:00Z", null)
        override val state: StateFlow<ConsentState> = MutableStateFlow(ConsentState("shop-1", true, mapOf(ConsentKind.MICROPHONE to r)))

        // A test double: the session only matters to the real repository, which sends the read as it.

        override suspend fun confirmLiveAs(
            session: com.teamterra.stockbridge.core.network.auth.StoredSession,
            shopId: String,
            kind: com.teamterra.stockbridge.core.model.api.ConsentKind
        ) = confirmLive(shopId, kind)

        override suspend fun refresh(shopId: String) = ApiResult.Ok(state.value)

        override suspend fun refreshStatus(shopId: String) = refresh(shopId)

        override suspend fun reload(): ApiResult<ConsentState>? = null

        override suspend fun grant(shopId: String, kind: ConsentKind, locale: Locale) = ApiResult.Failure(ApiError.Offline)

        override suspend fun revoke(kind: ConsentKind) = ApiResult.Ok(Unit)

        override fun clear() = Unit
    }

    private object Auto : OnboardingStore {
        override val prefs = MutableStateFlow(OnboardingPrefs(counterMode = CounterMode.Auto))

        override suspend fun setLanguageChosen() = Unit

        override suspend fun setDeclined(userId: String, shopId: String, kind: ConsentKind, declined: Boolean) = Unit

        override suspend fun setReviewed(userId: String, shopId: String) = Unit

        override suspend fun setCounterMode(mode: CounterMode) = Unit

        override suspend fun setSpeechEngine(engine: SpeechEngineChoice) = Unit
    }

    @Test
    fun theOwnersStopReachesTheScreenAndHoldsUntilStart() = runTest {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        val tokens = FakeTokenStore(null)
        val client = HttpClient(MockEngine { respondError(HttpStatusCode.NotFound) })
        val endpoint = ApiEndpoint { "https://api.test" }
        val outbox = Outbox(NoDao, OutboxSender(NoDao, { _, _ -> ApiResult.Ok(Unit) }, tokens), tokens, { null }, scope)
        val repo =
            CounterRepository(
                CounterApi(
                    client,
                    endpoint
                ),
                ShopApi(client, endpoint),
                tokens,
                Live,
                outbox,
                scope,
                MutableSharedFlow<EventOut>(),
                {
                    Locale.EN
                }
            )
        val defaults = object : AppDefaults {
            override val theme = ThemeMode.System
            override val localUrl = "http://localhost"
            override val azureUrl = ""
        }
        val settings = SettingsRepository(PreferenceDataStoreFactory.create { File(folder.root, "s.preferences_pb") }, defaults)
        val vm = CounterViewModel(repo, Live, Auto, settings, outbox)
        backgroundScope.launch { vm.ui.collect {} }

        repo.stoppedByOwner.value = true
        val stopped = vm.ui.first { it.stoppedByOwner }
        assertTrue(stopped.stoppedByOwner)
        assertFalse(shouldAutoStart(resumed = true, canListen = true, stoppedByOwner = stopped.stoppedByOwner, listen = ListenStatus.Off))

        vm.ownerStarts()
        val started = vm.ui.first { !it.stoppedByOwner }
        // Off never starts by itself, even after a Start in an earlier session: only the owner's tap opens the mic.
        assertFalse(shouldAutoStart(true, true, started.stoppedByOwner, ListenStatus.Off))
        // A failing recognizer never restarts by itself; a gate that reopened does.
        assertFalse(shouldAutoStart(true, true, false, ListenStatus.Stopped(StopReason.Failing)))
        assertTrue(shouldAutoStart(true, true, false, ListenStatus.Stopped(StopReason.NoConsent)))
        assertFalse(shouldAutoStart(true, true, false, ListenStatus.Stopped(StopReason.ConsentUnverified)))
        scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
    }
}
