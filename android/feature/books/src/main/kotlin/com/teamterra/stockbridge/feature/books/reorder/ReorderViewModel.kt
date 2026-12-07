package com.teamterra.stockbridge.feature.books.reorder

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.teamterra.stockbridge.core.model.api.ReorderOut
import com.teamterra.stockbridge.core.model.api.ReorderSend
import com.teamterra.stockbridge.core.model.api.ShopOut
import com.teamterra.stockbridge.core.network.auth.TokenStore
import com.teamterra.stockbridge.core.network.http.ApiError
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.core.network.shop.ShopApi
import com.teamterra.stockbridge.feature.books.BooksApi
import com.teamterra.stockbridge.feature.counter.ui.ShopZone
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ReorderLoad { Loading, Ready, Failed, OwnerOnly }

/** Why the last send didn't go, in the terms the screen needs. */
enum class SendProblem { BudgetChanged, AlreadySent, Stale, Offline, Failed }

data class ReorderUi(
    val load: ReorderLoad = ReorderLoad.Loading,
    val suggestion: ReorderOut? = null,
    val shop: ShopOut? = null,
    val order: Order? = null,
    val sending: Boolean = false,
    val problem: SendProblem? = null,
    /** The overage shown in the confirm dialog; null when the dialog is closed. */
    val confirmOver: Long? = null,
    val sent: ReorderOut? = null
) {
    val vanDay: LocalDate? get() = (sent ?: suggestion)?.forOn?.let(LocalDate::parse)
}

/**
 * The weekly reorder (task 23). The agent suggests, the owner edits one quantity per item and sends. The budget can't
 * be passed by accident: Send is off over the budget, and "Send anyway" needs the owner's yes in a dialog that shows
 * the overage, which is all the server will accept. An order is a money step, so it is never queued in the outbox:
 * with no network it stays on the screen to send again.
 */
@HiltViewModel
class ReorderViewModel
@Inject
constructor(private val api: BooksApi, private val shops: ShopApi, private val tokens: TokenStore) :
    ViewModel() {
    private val state = MutableStateFlow(ReorderUi())
    val ui: StateFlow<ReorderUi> = state.asStateFlow()

    init {
        load()
    }

    fun load(fresh: Boolean = false) {
        viewModelScope.launch {
            val session = tokens.current()
            val shopId = session?.shopIds?.firstOrNull()
            if (session == null || shopId == null || !session.role.equals(OWNER, ignoreCase = true)) {
                state.update { it.copy(load = ReorderLoad.OwnerOnly) }
                return@launch
            }
            if (state.value.order == null) state.update { it.copy(load = ReorderLoad.Loading) }
            val shop = (shops.shop(shopId) as? ApiResult.Ok)?.value
            val today = LocalDate.now(ShopZone)
            // The list is read first, every time. If it can't be read, nothing new is made: a fresh suggestion over
            // an order whose answer was lost could be sent again.
            val listed = (api.reorders(shopId) as? ApiResult.Ok)?.value?.items
            if (listed == null || shop == null) {
                state.update { it.copy(load = if (it.order != null) ReorderLoad.Ready else ReorderLoad.Failed) }
                return@launch
            }
            val ahead = listed.filter { LocalDate.parse(it.forOn).isAfter(today) }
            // One order per van day: if it already went (even from a tap whose answer was lost), show that receipt.
            val alreadySent = ahead.firstOrNull { it.status == SENT }
            if (alreadySent != null) {
                state.update { it.copy(load = ReorderLoad.Ready, suggestion = alreadySent, shop = shop, sent = alreadySent) }
                return@launch
            }
            val open = if (fresh) null else ahead.firstOrNull { it.status in OPEN }
            val suggestion = open ?: (api.newReorder(shopId, UUID.randomUUID().toString()) as? ApiResult.Ok)?.value
            if (suggestion == null) {
                state.update { it.copy(load = if (it.order != null) ReorderLoad.Ready else ReorderLoad.Failed) }
                return@launch
            }
            state.update {
                // A reload keeps the owner's quantities for items still in the order.
                val kept = it.order?.qty.orEmpty()
                val order = Order.of(suggestion, shop.budgetLeftPaise.toLong()).let { o ->
                    o.copy(
                        qty = kept.filterKeys { k ->
                            o.items.any { i ->
                                i.itemId ==
                                    k
                            }
                        }
                    )
                }
                it.copy(load = ReorderLoad.Ready, suggestion = suggestion, shop = shop, order = order)
            }
        }
    }

    fun change(itemId: String, delta: Int) = state.update { s -> s.copy(order = s.order?.change(itemId, delta), problem = null) }

    fun send() {
        val o = state.value.order ?: return
        if (o.canSend) post(0)
    }

    /** "Send anyway": opens the dialog with the overage now. */
    fun askAnyway() {
        val o = state.value.order ?: return
        if (o.canSendAnyway) state.update { it.copy(confirmOver = o.overPaise) }
    }

    fun dismissAnyway() = state.update { it.copy(confirmOver = null) }

    /** The owner's yes in the dialog: exactly the overage the dialog showed, nothing more. */
    fun confirmAnyway() {
        val over = state.value.confirmOver ?: return
        state.update { it.copy(confirmOver = null) }
        post(over)
    }

    /** The suggestion id, the body and the key of the last send, reused when the owner retries the same order. */
    private var lastSend: Triple<String, ReorderSend, String>? = null

    /** This order already went (an earlier tap whose answer was lost): show that receipt, never a fresh order. */
    private fun showSent(id: String, forOn: String?) {
        viewModelScope.launch {
            val shopId = tokens.current()?.shopIds?.firstOrNull() ?: return@launch
            // By its van day, scoped to this shop: not limited to the newest 20 suggestions (task 24).
            val page = if (forOn != null) api.sentFor(shopId, forOn) else api.reorders(shopId)
            val items = (page as? ApiResult.Ok)?.value?.items
            val sent = items?.firstOrNull { it.id == id && it.status == SENT } ?: items?.firstOrNull { forOn != null && it.status == SENT }
            // Found: the receipt. Not found (the read failed): a full reload, which also lands on the receipt.
            if (sent != null) state.update { it.copy(sent = sent, suggestion = sent, problem = null) } else load()
        }
    }

    private fun post(acceptedOver: Long) {
        val s = state.value
        val o = s.order ?: return
        val id = s.suggestion?.id ?: return
        if (s.sending) return
        viewModelScope.launch {
            state.update { it.copy(sending = true, problem = null) }
            val body = o.body(acceptedOver)
            // A retry of the same order keeps its key, so a send whose answer was lost is never applied twice.
            val key = lastSend?.takeIf { it.first == id && it.second == body }?.third ?: UUID.randomUUID().toString()
            lastSend = Triple(id, body, key)
            when (val r = api.sendReorder(id, body, key)) {
                is ApiResult.Ok -> state.update { it.copy(sending = false, sent = r.value) }

                is ApiResult.Failure -> {
                    val problem = problemOf(r.error)
                    state.update { it.copy(sending = false, problem = problem) }
                    when (problem) {
                        SendProblem.BudgetChanged -> load()
                        SendProblem.AlreadySent -> showSent((r.error as? ApiError.Http)?.problem?.detail ?: id, s.suggestion?.forOn)
                        SendProblem.Stale -> load(fresh = true)
                        else -> Unit
                    }
                }
            }
        }
    }

    companion object {
        const val OWNER = "SHOP_OWNER"
        private val OPEN = setOf("suggested", "edited")
        private const val SENT = "sent"

        fun problemOf(e: ApiError): SendProblem = when {
            e is ApiError.Offline || e is ApiError.Timeout -> SendProblem.Offline
            e is ApiError.Http && e.code == "over_budget" -> SendProblem.BudgetChanged
            e is ApiError.Http && e.code == "already_sent" -> SendProblem.AlreadySent
            e is ApiError.Http && e.code == "suggestion_stale" -> SendProblem.Stale
            else -> SendProblem.Failed
        }
    }
}
