package com.teamterra.stockbridge.feature.route.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.teamterra.stockbridge.feature.route.data.HandOver
import com.teamterra.stockbridge.feature.route.data.RouteRepository
import com.teamterra.stockbridge.feature.route.data.Visit
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Why the van could not finish a stop, as the server spells it. */
enum class FailReason(val wire: String) { ShopClosed("shop_closed"), OwnerAway("owner_absent"), OwnerRefused("owner_refused") }

/** The hand-over at one stop, on this phone: the counts typed, the ticks, and what the last action came to. */
data class HandOverUi(
    val counts: Map<String, Int> = emptyMap(),
    val batchChecked: Boolean = false,
    val papers: Set<String> = emptySet(),
    val code: String = "",
    val busy: Boolean = false,
    /** The driver chose to count again while the owner had not answered. */
    val recount: Boolean = false,
    val result: HandOver? = null
) {
    /** What was typed, never above the planned number (a re-plan can lower it while the screen is open). */
    fun count(moveId: String, planned: Int): Int = (counts[moveId] ?: planned).coerceIn(0, planned)

    /** The code is four digits. */
    val codeReady: Boolean get() = code.length == CODE_LENGTH && code.all(Char::isDigit)

    companion object {
        const val CODE_LENGTH = 4
    }
}

/**
 * One stop's hand-over (task 26). The count starts at the planned number and can only go down (the owners agreed to
 * that number); the batch tick is required; papers are ticked as handed over. Every action re-checks that the day is
 * fresh before it leaves the phone.
 */
@HiltViewModel
class HandOverViewModel
@Inject
constructor(private val repo: RouteRepository) :
    ViewModel(),
    HandOverActions {
    private val state = MutableStateFlow(HandOverUi())
    val ui: StateFlow<HandOverUi> = state.asStateFlow()

    override fun setCount(moveId: String, n: Int, planned: Int) {
        state.update { it.copy(counts = it.counts + (moveId to n.coerceIn(0, planned)), result = null) }
    }

    override fun checkBatch(checked: Boolean) = state.update { it.copy(batchChecked = checked) }

    override fun tickPaper(id: String, on: Boolean) = state.update { it.copy(papers = if (on) it.papers + id else it.papers - id) }

    override fun typeCode(raw: String) = state.update {
        it.copy(code = raw.filter(Char::isDigit).take(HandOverUi.CODE_LENGTH), result = null)
    }

    fun countAgain() = state.update { it.copy(recount = true, result = null, code = "") }

    private var leg: Set<String>? = null

    /** A re-plan changed the moves at this stop: the batch tick was for the old ones, so it is asked again. */
    fun onLeg(moveIds: Set<String>) {
        if (leg != null && leg != moveIds) state.update { it.copy(batchChecked = false) }
        leg = moveIds
    }

    fun dismissResult() = state.update { it.copy(result = null) }

    fun send(visit: Visit) = act {
        repo.count(visit, visit.items.associate { it.moveId to state.value.count(it.moveId, it.qty) }, state.value.papers.toList())
    }

    fun sendCode(visit: Visit) = act { repo.ownerCode(visit, state.value.code) }

    fun fail(visit: Visit, reason: FailReason) = act { repo.fail(visit, reason.wire) }

    private fun act(block: suspend () -> HandOver) {
        if (state.value.busy) return
        state.update { it.copy(busy = true, result = null) }
        viewModelScope.launch {
            val r = block()
            state.update {
                it.copy(
                    busy = false,
                    result = r,
                    recount = if (r == HandOver.Sent || r == HandOver.Saved) false else it.recount,
                    code = if (r is HandOver.Refused) "" else it.code
                )
            }
        }
    }
}
