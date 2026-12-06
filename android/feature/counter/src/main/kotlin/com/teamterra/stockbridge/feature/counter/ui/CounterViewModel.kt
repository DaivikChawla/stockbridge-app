package com.teamterra.stockbridge.feature.counter.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.teamterra.stockbridge.core.data.consent.ConsentRepository
import com.teamterra.stockbridge.core.data.onboarding.CounterMode
import com.teamterra.stockbridge.core.data.onboarding.OnboardingStore
import com.teamterra.stockbridge.core.data.outbox.Outbox
import com.teamterra.stockbridge.core.data.settings.SettingsRepository
import com.teamterra.stockbridge.feature.counter.data.Chosen
import com.teamterra.stockbridge.feature.counter.data.CounterRepository
import com.teamterra.stockbridge.feature.counter.data.CounterShop
import com.teamterra.stockbridge.feature.counter.data.CounterState
import com.teamterra.stockbridge.feature.counter.speech.ListenStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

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
    /** The owner pressed Stop (here or in the drawer): listening waits for their Start. */
    val stoppedByOwner: Boolean = false
) {
    /** Auto runs only with the owner's live microphone consent (server truth), whatever the saved mode says. */
    val auto: Boolean get() = mode == CounterMode.Auto && micConsent
}

/** The bill being made now; the counter service does the listening. */
interface CounterActions {
    fun choose(chosen: Chosen)

    fun reopen()

    fun answerPayment(yes: Boolean)

    fun closeCash()

    fun nextCustomer()

    fun simulatePayment(rupees: String)

    /** Demo mode: typed words with a Simulated amount make one Simulated bill; they never join the live pool. */
    fun simulateSale(text: String, rupees: String)

    fun switchToManual()

    fun priceOf(itemId: String): Long?
}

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

    val ui: StateFlow<CounterUi> =
        combine(base, settings.settings.map { it.demoMode }, outbox.pendingCount, repository.stoppedByOwner) { u, demo, pending, stopped ->
            u.copy(demo = demo, waitingToSend = pending, stoppedByOwner = stopped)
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
    }

    override fun choose(chosen: Chosen) = repository.choose(chosen)

    override fun reopen() = repository.reopen()

    override fun answerPayment(yes: Boolean) = repository.answerUnverified(yes)

    override fun closeCash() = repository.closeCash()

    override fun nextCustomer() = repository.nextCustomer()

    override fun simulatePayment(rupees: String) {
        val paise = rupeesToPaise(rupees) ?: return
        repository.simulatePayment(paise)
    }

    override fun simulateSale(text: String, rupees: String) {
        val paise = rupeesToPaise(rupees) ?: return
        if (text.isNotBlank()) repository.simulateSale(text.trim(), paise)
    }

    override fun switchToManual() {
        viewModelScope.launch { store.setCounterMode(CounterMode.Manual) }
    }

    override fun priceOf(itemId: String): Long? = repository.priceOf(itemId)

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
private const val MAX_PAISE = 10_000_000L
