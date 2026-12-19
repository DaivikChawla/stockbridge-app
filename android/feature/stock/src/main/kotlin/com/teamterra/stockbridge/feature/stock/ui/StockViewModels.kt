package com.teamterra.stockbridge.feature.stock.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.teamterra.stockbridge.core.data.session.Sessions
import com.teamterra.stockbridge.core.model.api.StockCountOut
import com.teamterra.stockbridge.core.model.api.StockItemOut
import com.teamterra.stockbridge.core.model.api.StockLotOut
import com.teamterra.stockbridge.core.network.http.ApiError
import com.teamterra.stockbridge.core.network.http.getOrNull
import com.teamterra.stockbridge.feature.stock.data.CountResult
import com.teamterra.stockbridge.feature.stock.data.StockFilter
import com.teamterra.stockbridge.feature.stock.data.StockRepository
import com.teamterra.stockbridge.feature.stock.data.StockRules
import com.teamterra.stockbridge.feature.stock.data.StockState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Who is signed in, for the top line and the helper banner. */
data class Who(val shopName: String? = null, val helperOrg: String? = null)

data class StockUi(
    val state: StockState = StockState(),
    val filter: StockFilter = StockFilter.All,
    val who: Who = Who(),
    val refreshing: Boolean = false
) {
    val items: List<StockItemOut> get() = StockRules.filter(state.stock?.items.orEmpty(), filter)

    val needsYou: StockItemOut? get() = state.stock?.items?.let(StockRules::needsYou)

    /** Items with a waiting offer to give stock away: the banner's "N items won't sell in time" (only gives; a take or a van-day question is not one). */
    val waitingGiveCount: Int get() = state.stock?.items?.count { it.waitingRequestId != null && it.waitingRequestKind == "give" } ?: 0

    val synthetic: Boolean get() = state.stock?.synthetic == true
}

/** The Stock tab (task 23). The daily alert's link opens it on Expiring through the repository's filter. */
@HiltViewModel
class StockViewModel
@Inject
constructor(private val repo: StockRepository, sessions: Sessions) : ViewModel() {
    private val who = MutableStateFlow(Who())
    private val refreshing = MutableStateFlow(false)

    val ui: StateFlow<StockUi> =
        combine(repo.state, repo.filter, who, refreshing) { s, f, w, r -> StockUi(s, f, w, r) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), StockUi(repo.state.value, repo.filter.value))

    init {
        viewModelScope.launch { who.value = whoOf(sessions) }
    }

    fun setFilter(f: StockFilter) = repo.setFilter(f)

    /**
     * Reads the shelf from the server. Runs each time the Stock tab is shown and on a pull down, so the list never
     * rests on the saved copy only because the live stream missed an event (a reset, a sale, a new delivery).
     */
    fun refresh() {
        viewModelScope.launch {
            refreshing.value = true
            try {
                repo.refresh()
            } finally {
                refreshing.value = false
            }
        }
    }

    companion object {
        private const val STOP_MS = 5_000L
    }
}

internal suspend fun whoOf(sessions: Sessions): Who {
    val me = sessions.me().getOrNull() ?: return Who()
    val shop = sessions.session.first()?.shopIds?.firstOrNull()
    return Who(shopName = me.shops.firstOrNull { it.id == shop }?.name, helperOrg = me.user.helperOrg)
}

data class FailedOffer(val lotId: String, val error: ApiError)

data class ItemUi(
    val state: StockState = StockState(),
    val itemId: String = "",
    /** p68: the lot whose offer is being sent, and whether the last offer failed. */
    val offering: String? = null,
    /** The lot whose last offer failed, so the error shows under that batch only. */
    val offerFailed: FailedOffer? = null
) {
    val item: StockItemOut? get() = state.stock?.items?.firstOrNull { it.itemId == itemId }
}

/** One item: its batches, its pace and what Stockbridge is doing about it. */
@HiltViewModel
class StockItemViewModel
@Inject
constructor(private val repo: StockRepository, handle: SavedStateHandle) : ViewModel() {
    private val itemId: String = checkNotNull(handle[ITEM_ID])

    private val offer = MutableStateFlow<Pair<String?, FailedOffer?>>(null to null)

    val ui: StateFlow<ItemUi> =
        combine(repo.state, offer) { state, (lot, failed) ->
            ItemUi(state, itemId, offering = lot, offerFailed = failed)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), ItemUi(repo.state.value, itemId))

    /** The shelf could not be read (opened from a link before the stock list): read it again. */
    fun retry() {
        viewModelScope.launch { repo.refresh() }
    }

    /** p68: offer [qty] of this lot to other shops (0 withdraws). */
    fun offer(lotId: String, qty: Int) {
        if (offer.value.first != null) return
        offer.value = lotId to null
        viewModelScope.launch {
            offer.value = null to repo.offer(lotId, qty)?.let { FailedOffer(lotId, it) }
        }
    }

    companion object {
        const val ITEM_ID = "itemId"
        private const val STOP_MS = 5_000L
    }
}

/** One lot to count: what the app expects, and the name to show. */
data class CountLot(val item: StockItemOut, val lot: StockLotOut)

data class CheckUi(
    val state: StockState = StockState(),
    val who: Who = Who(),
    val selected: String? = null,
    val counted: Int? = null,
    /** The batch [counted] was entered for; a number never moves to another batch when the shelf reloads. */
    val countedFor: String? = null,
    val saving: Boolean = false,
    val result: CountResult? = null,
    val recent: List<StockCountOut> = emptyList()
) {
    /** Every lot on the shelf, soonest expiry first: the order a helper walks the shelf in. */
    val lots: List<CountLot>
        get() = state.stock?.items.orEmpty().flatMap { i -> i.lots.map { CountLot(i, it) } }.sortedBy { it.lot.daysToExpiry }

    val current: CountLot? get() = lots.firstOrNull { it.lot.lotId == selected } ?: lots.firstOrNull()

    /** The number on the stepper: what was entered, else what the app expects. */
    val shown: Int get() = counted?.takeIf { countedFor != null && countedFor == current?.lot?.lotId } ?: current?.lot?.qty ?: 0

    val difference: Int get() = current?.let { StockRules.difference(shown, it.lot.qty) } ?: 0

    fun nameOf(lotId: String): String? = lots.firstOrNull { it.lot.lotId == lotId }?.let { "${it.item.name} ${it.lot.batchCode}" }
}

/** The weekly stock check (DESIGN.md 07): a JanAI Café helper or the owner counts one batch at a time. */
@HiltViewModel
class StockCheckViewModel
@Inject
constructor(private val repo: StockRepository, private val sessions: Sessions) : ViewModel() {
    private val local = MutableStateFlow(CheckUi())

    val ui: StateFlow<CheckUi> =
        combine(repo.state, local) { s, l -> l.copy(state = s) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), CheckUi(repo.state.value))

    init {
        viewModelScope.launch { local.update { it.copy(who = whoOf(sessions)) } }
        loadRecent()
    }

    fun select(lotId: String) = local.update { it.copy(selected = lotId, counted = null, countedFor = null, result = null) }

    /** A count for [lotId], the batch on screen; ignored if the shelf moved on to another batch since. */
    fun setCount(lotId: String, n: Int) {
        if (ui.value.current?.lot?.lotId != lotId) return
        local.update { it.copy(selected = lotId, counted = n.coerceIn(0, MAX_COUNT), countedFor = lotId, result = null) }
    }

    /** Saves the count shown now. The time of the count is fixed here, so a late send is judged by when it was made. */
    fun save(lotId: String) {
        val now = ui.value
        val lot = now.current?.takeIf { it.lot.lotId == lotId } ?: return
        if (now.saving) return
        local.update { it.copy(saving = true, result = null) }
        viewModelScope.launch {
            val r = repo.count(lot.lot.lotId, now.shown)
            local.update { it.copy(saving = false, result = r) }
            if (r is CountResult.Applied || r is CountResult.Flagged) {
                loadRecent()
                // Next batch on the walk, with its own expected number.
                val next = ui.value.lots.map { it.lot.lotId }.let { ids -> ids.getOrNull(ids.indexOf(lot.lot.lotId) + 1) }
                if (next != null) local.update { it.copy(selected = next, counted = null, countedFor = null) }
            }
        }
    }

    fun loadRecent() {
        viewModelScope.launch { local.update { it.copy(recent = repo.recentCounts()) } }
    }

    fun retry() {
        viewModelScope.launch { repo.refresh() }
        loadRecent()
    }

    private companion object {
        const val STOP_MS = 5_000L
        const val MAX_COUNT = 100_000
    }
}
