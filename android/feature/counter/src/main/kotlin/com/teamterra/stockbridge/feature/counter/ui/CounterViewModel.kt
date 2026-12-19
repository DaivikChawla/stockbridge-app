package com.teamterra.stockbridge.feature.counter.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.teamterra.stockbridge.core.data.consent.ConsentRepository
import com.teamterra.stockbridge.core.data.onboarding.CounterMode
import com.teamterra.stockbridge.core.data.onboarding.OnboardingStore
import com.teamterra.stockbridge.core.data.outbox.Outbox
import com.teamterra.stockbridge.core.data.outbox.OutboxEntity
import com.teamterra.stockbridge.core.data.outbox.OutboxKind
import com.teamterra.stockbridge.core.data.outbox.OutboxScope
import com.teamterra.stockbridge.core.data.outbox.OutboxState
import com.teamterra.stockbridge.core.data.settings.SettingsRepository
import com.teamterra.stockbridge.core.model.api.DemoLineOut
import com.teamterra.stockbridge.core.model.api.SaleOut
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.feature.counter.data.Chosen
import com.teamterra.stockbridge.feature.counter.data.CounterRepository
import com.teamterra.stockbridge.feature.counter.data.CounterShop
import com.teamterra.stockbridge.feature.counter.data.CounterState
import com.teamterra.stockbridge.feature.counter.data.ModeHint
import com.teamterra.stockbridge.feature.counter.data.suggestMode
import com.teamterra.stockbridge.feature.counter.speech.ListenStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The demo panel's lines from the server: loading, loaded, or failed (with Retry). */
sealed interface DemoLines {
    data object Loading : DemoLines

    data object Failed : DemoLines

    data class Loaded(val lines: List<DemoLineOut>) : DemoLines
}

/** Everything the Counter screen shows. Android's own permissions are read by the screen itself. */
data class CounterUi(
    val counter: CounterState = CounterState(),
    val shop: CounterShop = CounterShop(),
    val listen: ListenStatus = ListenStatus.Off,
    val mode: CounterMode = CounterMode.Manual,
    val consentsLoaded: Boolean = false,
    val micConsent: Boolean = false,
    val alertsConsent: Boolean = false,
    val demo: Boolean = false,
    val waitingToSend: Int = 0,
    /** Bills the server refused for good, waiting in Bills for the owner to see them (task 32b). */
    val notSaved: Int = 0,
    /** The owner pressed Stop (here or in the drawer): listening waits for their Start. */
    val stoppedByOwner: Boolean = false,
    /** The other mode may suit the shop better today (task 21). */
    val hint: ModeHint? = null,
    /** Demo mode only: the server's demo lines for the panel (task 24c). */
    val demoLines: DemoLines = DemoLines.Loading
) {
    /** Auto runs only with the owner's live microphone consent (server truth), whatever the saved mode says. */
    val auto: Boolean get() = mode == CounterMode.Auto && micConsent
}

/** The bill being made now; the counter service does the listening. */
interface CounterActions {
    fun choose(chosen: Chosen)

    fun reopen()

    /** [hash]: the alert that was on screen for this tap. */
    fun answerPayment(yes: Boolean, hash: String)

    fun closeCash()

    fun nextCustomer()

    /** Clears the ongoing Auto bill and heard history on screen. */
    fun clearCounter() = Unit

    /** Clears the Auto counter session (current bill, heard words, and swipe-deck history on screen). */
    fun clearSession() = Unit

    /** Changes one open heard line's quantity by [delta] (+1 / -1) before billing. */
    fun adjustLineQty(lineId: String, delta: Int) = Unit

    /** Removes one open heard line from the ongoing bill before billing. */
    fun removeLine(lineId: String) = Unit

    fun simulatePayment(rupees: String)

    /** Demo mode: one of the server's demo lines with a Simulated amount makes one Simulated bill (task 24c). */
    fun simulateSale(line: Int, rupees: String)

    /** Demo mode: read the server's demo lines again after a failure. */
    fun reloadDemoLines() = Unit

    fun switchToManual()

    fun priceOf(itemId: String): Long?

    /** The mode switch and the hint's Switch (task 21). */
    fun setMode(mode: CounterMode) = Unit

    /** "Not today" on the mode hint. */
    fun dismissHint() = Unit

    /** The question is being read aloud: Auto must not take the phone's own voice for a customer's. */
    fun onSpoken(question: String) = Unit

    /** The owner gives up a payment waiting for its items (they are told how to add that bill by hand). */
    fun dropHandoff(hash: String) = Unit

    /** The payment whose button is opening Manual: Manual takes that one. */
    fun pickForManual(hash: String) = Unit
}

/**
 * A bill that will never be sent and kept its items: the owner is told on the Counter until they have seen it in
 * Bills. Rows refused before task 32b kept nothing, so there is nothing to show for them.
 */
private fun isRefusedBill(row: OutboxEntity) =
    row.kind == OutboxKind.Sale && (row.state == OutboxState.Failed || row.state == OutboxState.Rejected) && row.bodyJson.isNotBlank()

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CounterViewModel
@Inject
constructor(
    private val repository: CounterRepository,
    private val consents: ConsentRepository,
    private val store: OnboardingStore,
    settings: SettingsRepository,
    outbox: Outbox
) : ViewModel(),
    CounterActions {
    private val stop = SharingStarted.WhileSubscribed(STOP_MS)

    private val base =
        combine(repository.state, repository.shop, repository.listen, consents.state, store.prefs) { s, shop, listen, c, p ->
            CounterUi(s, shop, listen, p.counterMode, c.loaded, c.micAllowed, c.alertsAllowed)
        }

    private val notSaved =
        repository.state.map { it.shopId }.distinctUntilChanged().flatMapLatest { shop ->
            if (shop == null) flowOf(0) else outbox.observe(OutboxScope.shop(shop)).map { rows -> rows.count(::isRefusedBill) }
        }

    private val bills = MutableStateFlow<List<SaleOut>>(emptyList())
    private val dismissed = MutableStateFlow(false)
    private val demoLines = MutableStateFlow<DemoLines>(DemoLines.Loading)

    val ui: StateFlow<CounterUi> =
        combine(
            combine(
                base,
                settings.settings.map {
                    it.demoMode
                },
                outbox.pendingCount,
                repository.stoppedByOwner,
                notSaved
            ) { u, demo, pending, stopped, refused ->
                u.copy(demo = demo, waitingToSend = pending, stoppedByOwner = stopped, notSaved = refused)
            },
            bills,
            dismissed,
            demoLines
        ) { u, recent, off, lines ->
            val mode = if (u.auto) CounterMode.Auto else CounterMode.Manual
            u.copy(hint = if (off || !u.consentsLoaded) null else suggestMode(mode, u.micConsent, recent, ::isToday), demoLines = lines)
        }
            .stateIn(viewModelScope, stop, CounterUi())

    init {
        viewModelScope.launch {
            val shop = repository.state.value.shopId
            if (shop != null) {
                if (!consents.state.value.loaded) consents.refresh(shop)
                repository.load(shop)
            }
        }
        // Demo mode only: the panel's lines come from the server (never typed on the phone).
        viewModelScope.launch {
            settings.settings.map { it.demoMode }.distinctUntilChanged().collect { on ->
                if (on) reloadDemoLines() else demoLines.value = DemoLines.Loading
            }
        }
        // The hint reads the shop's recent bills again whenever a bill is settled on this counter.
        viewModelScope.launch {
            repository.state.map { it.sale?.id to it.sale?.status }.distinctUntilChanged().collect {
                repository.recentBills()?.let { bills.value = it }
            }
        }
    }

    override fun choose(chosen: Chosen) = repository.choose(chosen)

    override fun reopen() = repository.reopen()

    override fun answerPayment(yes: Boolean, hash: String) = repository.answerUnverified(yes, hash)

    override fun onSpoken(question: String) = repository.onSpoken(question)

    override fun dropHandoff(hash: String) = repository.dropHandoff(hash)

    override fun pickForManual(hash: String) = repository.pickForManual(hash)

    override fun closeCash() = repository.closeCash()

    override fun nextCustomer() = repository.nextCustomer()

    override fun clearCounter() = repository.clearCounter()

    override fun clearSession() = repository.clearSession()

    override fun adjustLineQty(lineId: String, delta: Int) = repository.adjustLineQty(lineId, delta)

    override fun removeLine(lineId: String) = repository.removeLine(lineId)

    override fun simulatePayment(rupees: String) {
        val paise = rupeesToPaise(rupees) ?: return
        repository.simulatePayment(paise)
    }

    override fun simulateSale(line: Int, rupees: String) {
        val paise = rupeesToPaise(rupees) ?: return
        repository.simulateSale(line, paise)
    }

    override fun reloadDemoLines() {
        demoLines.value = DemoLines.Loading
        viewModelScope.launch {
            demoLines.value =
                when (val r = repository.demoLines()) {
                    is ApiResult.Ok -> DemoLines.Loaded(r.value)
                    is ApiResult.Failure -> DemoLines.Failed
                }
        }
    }

    override fun switchToManual() {
        viewModelScope.launch { store.setCounterMode(CounterMode.Manual) }
    }

    override fun priceOf(itemId: String): Long? = repository.priceOf(itemId)

    override fun setMode(mode: CounterMode) {
        viewModelScope.launch { store.setCounterMode(mode) }
        dismissed.value = true
    }

    override fun dismissHint() {
        dismissed.value = true
    }

    /** The owner's Start: a Stop no longer holds. */
    fun ownerStarts() {
        repository.stoppedByOwner.value = false
    }

    /** Android refused to start the service (the app was not in the foreground). */
    fun startRefused() {
        repository.listen.value = ListenStatus.Stopped(com.teamterra.stockbridge.feature.counter.speech.StopReason.StartNotAllowed)
    }

    override fun onCleared() {
        // A tap still inside its undo window is sent rather than lost.
        repository.sendChosenNow()
    }

    private companion object {
        const val STOP_MS = 5_000L
    }
}

/** "313" or "313.50" to paise; null if it isn't an amount the server takes (₹1 lakh at most). */
fun rupeesToPaise(text: String): Long? {
    val clean = text.trim().replace(",", "")
    if (!Regex("^[0-9]{1,6}(\\.[0-9]{1,2})?$").matches(clean)) return null
    val rupees = clean.substringBefore('.').toLong()
    val paise = clean.substringAfter('.', "").padEnd(2, '0').toLong()
    return (rupees * PAISE + paise).takeIf { it in 1..MAX_PAISE }
}

private const val PAISE = 100L

/** Shop days are Indian days: a bill made after midnight in Bengaluru is today's. */
val ShopZone: java.time.ZoneId = java.time.ZoneId.of("Asia/Kolkata")

/** Whether [sale] was made today, shop time. */
fun isToday(sale: SaleOut, now: java.time.Instant = java.time.Instant.now()): Boolean = runCatching {
    java.time.OffsetDateTime.parse(sale.clientCreatedAt).atZoneSameInstant(ShopZone).toLocalDate() == now.atZone(ShopZone).toLocalDate()
}.getOrDefault(false)
private const val MAX_PAISE = 10_000_000L
