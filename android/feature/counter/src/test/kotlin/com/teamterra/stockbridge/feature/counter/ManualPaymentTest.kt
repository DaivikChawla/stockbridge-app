package com.teamterra.stockbridge.feature.counter

import com.teamterra.stockbridge.core.data.consent.ConsentRecord
import com.teamterra.stockbridge.core.data.consent.ConsentRepository
import com.teamterra.stockbridge.core.data.consent.ConsentState
import com.teamterra.stockbridge.core.data.outbox.Outbox
import com.teamterra.stockbridge.core.data.outbox.OutboxDao
import com.teamterra.stockbridge.core.data.outbox.OutboxEntity
import com.teamterra.stockbridge.core.data.outbox.OutboxSender
import com.teamterra.stockbridge.core.data.outbox.OutboxState
import com.teamterra.stockbridge.core.model.api.ConsentKind
import com.teamterra.stockbridge.core.model.api.EventOut
import com.teamterra.stockbridge.core.model.api.Locale
import com.teamterra.stockbridge.core.network.ApiEndpoint
import com.teamterra.stockbridge.core.network.auth.StoredSession
import com.teamterra.stockbridge.core.network.http.ApiError
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.core.network.shop.ShopApi
import com.teamterra.stockbridge.core.testing.FakeTokenStore
import com.teamterra.stockbridge.core.testing.testSession
import com.teamterra.stockbridge.feature.counter.Samples.payment
import com.teamterra.stockbridge.feature.counter.Samples.sale
import com.teamterra.stockbridge.feature.counter.Samples.view
import com.teamterra.stockbridge.feature.counter.data.AlertTicket
import com.teamterra.stockbridge.feature.counter.data.CounterApi
import com.teamterra.stockbridge.feature.counter.data.CounterEvent
import com.teamterra.stockbridge.feature.counter.data.CounterRepository
import com.teamterra.stockbridge.feature.counter.data.ManualPayment
import com.teamterra.stockbridge.feature.counter.speech.SarvamSpeechEngine
import com.teamterra.stockbridge.feature.counter.ui.ManualViewModel
import com.teamterra.stockbridge.feature.counter.upi.UpiApp
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Which Manual bill a payment lands on (issue #56, money). The Counter tab's Manual lives on while Auto is on: it used to
 * take every payment Auto heard nothing for, and keep it for the next bill, whoever that was for.
 */
@OptIn(ExperimentalCoroutinesApi::class)
// runBlocking, not runTest: the repository's own loops run on the test's Main dispatcher, and runTest would drive them
// on its clock. Nothing here needs virtual time.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ManualPaymentTest {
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

        override suspend fun confirmLiveAs(session: StoredSession, shopId: String, kind: ConsentKind) = confirmLive(shopId, kind)

        override suspend fun refresh(shopId: String) = ApiResult.Ok(state.value)

        override suspend fun refreshStatus(shopId: String) = refresh(shopId)

        override suspend fun reload(): ApiResult<ConsentState>? = null

        override suspend fun grant(shopId: String, kind: ConsentKind, locale: Locale) = ApiResult.Failure(ApiError.Offline)

        override suspend fun revoke(kind: ConsentKind) = ApiResult.Ok(Unit)

        override fun clear() = Unit
    }

    private lateinit var scope: CoroutineScope
    private lateinit var repo: CounterRepository
    private lateinit var engines: SpeechEngines

    private val ticket = requireNotNull(AlertTicket.of(testSession("https://api.test")))
    private val late = ManualPayment.Late(24000, UpiApp.PhonePe, "hash-late", 0, ticket)
    private val waiting = CounterEvent.PaymentPosted(view(), payment("waiting"))

    @Before
    fun start() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        val tokens = FakeTokenStore(testSession("https://api.test"))
        val client = HttpClient(MockEngine { respondError(HttpStatusCode.NotFound) })
        val endpoint = ApiEndpoint { "https://api.test" }
        val outbox = Outbox(NoDao, OutboxSender(NoDao, { _, _ -> ApiResult.Ok(Unit) }, tokens), tokens, { null }, scope)
        repo =
            CounterRepository(
                CounterApi(client, endpoint),
                ShopApi(client, endpoint),
                tokens,
                Live,
                outbox,
                scope,
                MutableSharedFlow<EventOut>(),
                { Locale.EN }
            )
        engines = SpeechEngines(RuntimeEnvironment.getApplication(), client, tokens)
    }

    @After
    fun stop() {
        scope.cancel()
        Dispatchers.resetMain()
    }

    private fun manual() = ManualViewModel(repo, engines, Live)

    /** The payment on the bill now; [ManualViewModel.ui] only runs while something collects it. */
    private suspend fun ManualViewModel.payment() = ui.first().draft.payment

    @Test
    fun onScreenItTakesAPaymentThatArrives() = runBlocking {
        val vm = manual()
        repo.dispatch(waiting)
        assertEquals("pay-1", (vm.payment() as ManualPayment.Waiting).paymentId)
    }

    @Test
    fun behindAutoItTakesNothing() = runBlocking {
        val vm = manual()
        vm.shown(false)
        repo.dispatch(waiting)
        assertNull(vm.payment())
        // Back in Manual with the payment still open: offered now, as when Manual first opens.
        vm.shown(true)
        assertEquals("pay-1", (vm.payment() as ManualPayment.Waiting).paymentId)
    }

    @Test
    fun aPaymentAutoBilledIsNotOfferedAgain() = runBlocking {
        val vm = manual()
        vm.shown(false)
        repo.dispatch(waiting)
        repo.dispatch(CounterEvent.PaymentPosted(view(), payment("saved", sale("saved", lines = Samples.savedLines))))
        vm.shown(true)
        assertNull(vm.payment())
    }

    @Test
    fun aBillWithItemsKeepsItsPaymentUnlessAutoBillsIt() = runBlocking {
        val vm = manual()
        repo.dispatch(waiting)
        vm.tap("parle_g_10")
        vm.shown(false)
        assertEquals("pay-1", (vm.payment() as ManualPayment.Waiting).paymentId)
        repo.dispatch(CounterEvent.PaymentPosted(view(), payment("saved", sale("saved", lines = Samples.savedLines))))
        assertNull(vm.payment())
        assertEquals("the items stay", 1, vm.ui.first().draft.qtyOf("parle_g_10"))
    }

    @Test
    fun anEmptyBillLetsItsPaymentGoWhenHidden() = runBlocking {
        val vm = manual()
        repo.dispatch(waiting)
        vm.shown(false)
        assertNull(vm.payment())
    }

    @Test
    fun aLateAlertGoesBackToTheCounterForItsOwnManual() = runBlocking {
        val hidden = manual()
        repo.dispatch(CounterEvent.HandedToManual(late))
        assertEquals(late, hidden.payment())
        hidden.shown(false)
        assertNull(hidden.payment())
        // "Add items" on the counter opens another Manual: it must get the alert, not an empty bill.
        assertEquals(late, manual().payment())
        assertNull(hidden.payment())
    }

    @Test
    fun aBillBeingClosedAsCashLeavesALateAlertForTheNextBill() = runBlocking {
        val vm = manual()
        vm.askCash()
        repo.dispatch(CounterEvent.HandedToManual(late))
        assertNull("the owner is closing this one as cash", vm.payment())
        vm.next()
        assertEquals("the next bill gets it", late, vm.payment())
    }

    @Test
    fun backToTheItemsTheBillTakesTheAlert() = runBlocking {
        val vm = manual()
        vm.askCash()
        repo.dispatch(CounterEvent.HandedToManual(late))
        vm.backToItems()
        assertEquals(late, vm.payment())
    }

    @Test
    fun aLateAlertComesBackWhenItsManualShowsAgain() = runBlocking {
        val vm = manual()
        repo.dispatch(CounterEvent.HandedToManual(late))
        vm.tap("parle_g_10")
        vm.shown(false)
        vm.shown(true)
        assertEquals("nobody else took it", late, vm.payment())
    }

    @Test
    fun sarvamUsesCodemixHindiEvenWhenUiIsEnglish() {
        val engine = engines.sarvam(ticket) as SarvamSpeechEngine
        assertEquals("hi", engine.locale)
    }
}
