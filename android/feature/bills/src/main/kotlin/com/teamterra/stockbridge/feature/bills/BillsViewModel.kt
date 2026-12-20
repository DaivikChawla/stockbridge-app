package com.teamterra.stockbridge.feature.bills

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.teamterra.stockbridge.core.data.outbox.Outbox
import com.teamterra.stockbridge.core.data.outbox.OutboxScope
import com.teamterra.stockbridge.core.data.realtime.RealtimeRepository
import com.teamterra.stockbridge.core.model.api.CatalogueItemOut
import com.teamterra.stockbridge.core.model.api.EventType
import com.teamterra.stockbridge.core.model.api.ManualItem
import com.teamterra.stockbridge.core.model.api.SaleAnswer
import com.teamterra.stockbridge.core.model.api.SaleEditIn
import com.teamterra.stockbridge.core.model.api.SaleOut
import com.teamterra.stockbridge.core.network.http.ApiError
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.feature.counter.data.CounterApi
import com.teamterra.stockbridge.feature.counter.data.CounterRepository
import com.teamterra.stockbridge.feature.counter.data.CounterRules
import com.teamterra.stockbridge.feature.counter.data.ManualDraft
import com.teamterra.stockbridge.feature.counter.ui.ShopZone
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** How loading the bills went. */
enum class Load { Loading, Ready, Failed }

data class BillsUi(
    val range: BillRange = BillRange.Today,
    val load: Load = Load.Loading,
    val summary: BillSummary = BillSummary(emptyList(), 0, 0, 0),
    val catalogue: Map<String, CatalogueItemOut> = emptyMap(),
    val today: LocalDate = LocalDate.now(ShopZone)
) {
    fun label(itemId: String): String = catalogue[itemId]?.name ?: itemId
}

/** The Bills list (task 21): the last 7 shop days from the server, plus bills still waiting in the outbox. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class BillsViewModel
@Inject
constructor(
    private val api: CounterApi,
    private val counter: CounterRepository,
    private val outbox: Outbox,
    realtime: RealtimeRepository
) : ViewModel() {
    private val range = MutableStateFlow(BillRange.Today)
    private val load = MutableStateFlow(Load.Loading)
    private val sales = MutableStateFlow<List<SaleOut>>(emptyList())

    private val queued =
        counter.state.map { it.shopId }.flatMapLatest { shop ->
            if (shop == null) flowOf(emptyList()) else outbox.observe(OutboxScope.shop(shop))
        }

    val ui: StateFlow<BillsUi> =
        combine(range, load, sales, queued, counter.shop) { r, l, s, q, shop ->
            val today = LocalDate.now(ShopZone)
            val rows = s.mapNotNull(::rowOf) + q.mapNotNull(::rowOf)
            BillsUi(r, l, summarize(rows, r, today), shop.catalogue, today)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), BillsUi())

    init {
        // Load for the shop signed in now, and again whenever it changes (sign-in finishing, another shop).
        viewModelScope.launch {
            counter.state.map { it.shopId }.distinctUntilChanged().collect { if (it != null) refresh() }
        }
        viewModelScope.launch {
            realtime.events.collect { e ->
                if (e.type == EventType.SALE_SAVED || e.type == EventType.SALE_UPDATED || e.type == EventType.SALE_NEEDS_ANSWER) refresh()
            }
        }
    }

    fun setRange(r: BillRange) {
        range.value = r
    }

    /** The owner has read why this bill was not saved. */
    fun dismiss(refused: RefusedBill) {
        viewModelScope.launch { outbox.dismiss(refused.outboxId) }
    }

    fun refresh() {
        viewModelScope.launch {
            val shop = counter.state.value.shopId ?: return@launch
            if (sales.value.isEmpty()) load.value = Load.Loading
            val since = LocalDate.now(ShopZone).minusDays(WEEK_DAYS - 1).atStartOfDay(ShopZone).toInstant().toString()
            val all = mutableListOf<SaleOut>()
            var cursor: String? = null
            var pages = 0
            do {
                when (val r = api.sales(shop, since, cursor)) {
                    is ApiResult.Ok -> {
                        all += r.value.items
                        cursor = r.value.nextCursor
                    }

                    is ApiResult.Failure -> {
                        load.value = if (sales.value.isEmpty()) Load.Failed else Load.Ready
                        return@launch
                    }
                }
                pages++
            } while (cursor != null && pages < MAX_PAGES)
            sales.value = all
            load.value = Load.Ready
        }
    }

    private companion object {
        const val STOP_MS = 5_000L
        const val MAX_PAGES = 5
    }
}

/** Why a change to a bill didn't go through, in the terms the screen needs. */
enum class EditProblem { Changed, WindowClosed, DoesNotAddUp, OnKhata, StockCounted, NotEditable, Offline, Failed }

data class BillDetailUi(
    val sale: SaleOut? = null,
    val load: Load = Load.Loading,
    val catalogue: Map<String, CatalogueItemOut> = emptyMap(),
    /** The bill being changed (null when not editing). */
    val editing: ManualDraft? = null,
    val saving: Boolean = false,
    val problem: EditProblem? = null,
    /** The owner's pick on a bill that needs an answer, held for the undo window before it is sent. */
    val chosen: String? = null
) {
    fun label(itemId: String): String = catalogue[itemId]?.let { "${it.name} ${it.pack}" } ?: itemId

    fun priceOf(itemId: String): Long? = catalogue[itemId]?.mrpPaise?.toLong()

    /** Whether "Change bill" may show: the server says it can be changed, and the window is still open here. */
    fun canEdit(now: Instant = Instant.now()): Boolean {
        val s = sale ?: return false
        if (!s.editable) return false
        val until = s.editableUntil?.let(::parseInstant) ?: return true
        return now.isBefore(until)
    }
}

/** One bill: its detail, its one-tap question if it needs one, and changing it (task 21). */
@HiltViewModel
class BillDetailViewModel
@Inject
constructor(
    private val api: CounterApi,
    private val counter: CounterRepository,
    savedState: SavedStateHandle,
    realtime: RealtimeRepository
) : ViewModel() {
    private val saleId: String = checkNotNull(savedState["saleId"])
    private val local = MutableStateFlow(BillDetailUi())
    private var answerJob: Job? = null

    val ui: StateFlow<BillDetailUi> =
        combine(local, counter.shop) { u, shop -> u.copy(catalogue = shop.catalogue) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), BillDetailUi())

    init {
        reload()
        viewModelScope.launch {
            realtime.events.collect { e -> if (e.entityId == saleId && local.value.editing == null && local.value.chosen == null) reload() }
        }
    }

    fun reload() {
        viewModelScope.launch {
            when (val r = api.sale(saleId)) {
                is ApiResult.Ok -> local.update { it.copy(sale = r.value, load = Load.Ready) }
                is ApiResult.Failure -> local.update { it.copy(load = if (it.sale == null) Load.Failed else Load.Ready) }
            }
        }
    }

    // ---------------------------------------------------------------- the one-tap answer

    /** A pack: shown as chosen at once; sent after the undo window. */
    fun answer(line: Int?, itemId: String) = send(itemId, SaleAnswer(line = line, itemId = itemId))

    /** "Yes, this is the bill" or "Not this bill" on a confirm question, with the same undo window. */
    fun confirm(yes: Boolean) = send(if (yes) CHOSE_YES else CHOSE_NO, SaleAnswer(confirm = yes))

    private fun send(chosen: String, answer: SaleAnswer) {
        val sale = local.value.sale ?: return
        local.update { it.copy(chosen = chosen, problem = null) }
        answerJob?.cancel()
        answerJob =
            viewModelScope.launch {
                delay(CounterRules.UNDO_MS)
                val body = answer.copy(version = sale.version)
                val key = UUID.nameUUIDFromBytes("answer|$saleId|${sale.version}|$chosen".toByteArray()).toString()
                when (val r = api.answer(saleId, body, key)) {
                    is ApiResult.Ok -> local.update { it.copy(sale = r.value, chosen = null) }

                    is ApiResult.Failure -> {
                        val p = editProblem(r.error).let { if (it == EditProblem.NotEditable) EditProblem.Changed else it }
                        local.update { it.copy(chosen = null, problem = p) }
                        reload()
                    }
                }
            }
    }

    fun undoAnswer() {
        answerJob?.cancel()
        local.update { it.copy(chosen = null) }
    }

    // ---------------------------------------------------------------- changing the bill

    fun startEdit() {
        val sale = local.value.sale ?: return
        var d = ManualDraft(id = UUID.randomUUID().toString())
        sale.lines.forEach { d = d.add(it.itemId, it.qty) }
        local.update { it.copy(editing = d, problem = null) }
    }

    fun cancelEdit() = local.update { it.copy(editing = null, problem = null) }

    fun editDraft(change: (ManualDraft) -> ManualDraft) = local.update { u ->
        u.editing?.let { u.copy(editing = change(it), problem = null) }
            ?: u
    }

    /** Sends the change with the version the owner saw; a cash bill sends the new total they saw. */
    fun saveEdit() {
        val u = local.value
        val sale = u.sale ?: return
        val draft = u.editing ?: return
        if (draft.lines.isEmpty() || u.saving) return
        val cash = sale.paymentSource == "cash"
        val total = draft.totalPaise(u::priceOf)
        val body =
            SaleEditIn(
                items = draft.lines.map { ManualItem(it.itemId, it.qty) },
                version = sale.version,
                ownerConfirmed = cash,
                confirmedTotalPaise = if (cash) total?.toInt() else null
            )
        local.update { it.copy(saving = true, problem = null) }
        viewModelScope.launch {
            // One key per exact change: other items after a refusal are a new request, not a replay.
            val items = body.items.joinToString(",") { "${it.itemId}x${it.qty}" }
            val key = UUID.nameUUIDFromBytes(
                "edit|$saleId|${sale.version}|${draft.id}|$items|${body.confirmedTotalPaise}".toByteArray()
            ).toString()
            when (val r = api.editSale(saleId, body, key)) {
                is ApiResult.Ok -> local.update { it.copy(sale = r.value, editing = null, saving = false) }

                is ApiResult.Failure -> {
                    val p = editProblem(r.error)
                    // A bill that changed or can no longer be changed leaves the editor: the owner looks at the bill as
                    // it is now before trying again, so an old draft never overwrites a newer bill. Otherwise the
                    // draft stays for a fix (items that don't add up, offline).
                    val leave = p == EditProblem.Changed || p == EditProblem.WindowClosed || p == EditProblem.NotEditable
                    local.update { it.copy(saving = false, problem = p, editing = if (leave) null else it.editing) }
                    if (leave) reload()
                }
            }
        }
    }

    private companion object {
        const val STOP_MS = 5_000L
    }
}

const val CHOSE_YES = "yes"
const val CHOSE_NO = "no"

internal fun editProblem(e: ApiError): EditProblem = when {
    e.offline() -> EditProblem.Offline

    e is ApiError.Http -> when (e.code) {
        "version_conflict", "total_changed", "route_changed" -> EditProblem.Changed
        "edit_window_closed" -> EditProblem.WindowClosed
        "does_not_add_up" -> EditProblem.DoesNotAddUp
        "on_khata" -> EditProblem.OnKhata
        "stock_counted" -> EditProblem.StockCounted
        "not_editable", "not_waiting" -> EditProblem.NotEditable
        else -> EditProblem.Failed
    }

    else -> EditProblem.Failed
}

private fun ApiError.offline() = this == ApiError.Offline || this == ApiError.Timeout
