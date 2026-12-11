package com.teamterra.stockbridge.feature.counter.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.teamterra.stockbridge.core.data.consent.ConsentRepository
import com.teamterra.stockbridge.core.model.api.CatalogueItemOut
import com.teamterra.stockbridge.core.model.api.ParsedLineOut
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.feature.counter.ManualMic
import com.teamterra.stockbridge.feature.counter.MicState
import com.teamterra.stockbridge.feature.counter.SpeechEngines
import com.teamterra.stockbridge.feature.counter.data.CounterRepository
import com.teamterra.stockbridge.feature.counter.data.ManualClose
import com.teamterra.stockbridge.feature.counter.data.ManualDraft
import com.teamterra.stockbridge.feature.counter.data.ManualPayment
import com.teamterra.stockbridge.feature.counter.data.ManualSave
import com.teamterra.stockbridge.feature.counter.speech.ListenStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Where Manual is in making one bill. */
sealed interface ManualStep {
    /** Tapping or saying items; the payment panel below. */
    data object Building : ManualStep

    /** "Paid in cash?": the big total, Yes, On khata, Change items. */
    data object CashConfirm : ManualStep

    data object Saving : ManualStep

    /** The server's answer: saved, or doesn't add up (fix it in Bills). */
    data class Done(val result: ManualSave) : ManualStep
}

/** The bill can still change: it is not on its way to the server, and not done. */
private val ManualStep.open: Boolean get() = this == ManualStep.Building || this == ManualStep.CashConfirm

/** Everything Manual shows. */
data class ManualUi(
    val draft: ManualDraft = ManualDraft(id = ""),
    val tiles: List<String> = emptyList(),
    val catalogue: Map<String, CatalogueItemOut> = emptyMap(),
    val step: ManualStep = ManualStep.Building,
    val mic: MicState = MicState.Idle,
    /** Auto is listening on this phone: one mic owner, so "Say items" waits. */
    val autoListening: Boolean = false,
    val micConsent: Boolean = false,
    /** Spoken words that couldn't be read back (offline, or nothing matched). */
    val unread: String? = null,
    /** The last change the owner can take back within the undo window (an answer to an unclear pack). */
    val undo: ManualDraft? = null,
    val khataNames: List<String> = emptyList(),
    /** A notice for the last save: the late alert's bill waits for the network, or its payment was dropped. */
    val notice: ManualSave? = null
) {
    fun priceOf(itemId: String): Long? = catalogue[itemId]?.mrpPaise?.toLong()

    fun label(itemId: String): String = catalogue[itemId]?.let { "${it.name} ${it.pack}" } ?: itemId
}

/** Manual's taps. An interface so previews and Compose tests can drive the screen without the repository. */
interface ManualActions {
    fun tap(itemId: String)

    fun takeOne(itemId: String)

    fun setQty(itemId: String, qty: Int)

    fun clear()

    fun answer(itemId: String)

    fun skipAsk()

    fun undoAnswer()

    fun typeAmount(paise: Long)

    fun saveUpi()

    fun askCash()

    fun confirmCash(khataLabel: String?)

    fun backToItems()

    fun next()

    fun holdStart(hasPermission: Boolean)

    fun holdEnd()
}

@HiltViewModel
class ManualViewModel
@Inject
constructor(
    private val repository: CounterRepository,
    private val engines: SpeechEngines,
    consents: ConsentRepository
) : ViewModel(),
    ManualActions {
    private val local = MutableStateFlow(ManualUi(draft = newDraft(claim = true)))
    private var hasMic = false

    /** Whether this Manual is on screen. Hidden, it takes no payment: Auto may be running (issue #56, money). */
    private var shown = true
    private var undoJob: Job? = null

    private val mic =
        ManualMic(
            scope = viewModelScope,
            micStart = { repository.micStart(hasMic) },
            isCurrent = repository::isCurrent,
            newEngine = engines::holdToTalk,
            onState = { s -> local.update { it.copy(mic = s) } },
            onWords = ::heard
        )

    val ui: StateFlow<ManualUi> =
        combine(local, repository.topItems, repository.shop, repository.listen, consents.state) { u, top, shop, listen, c ->
            u.copy(
                tiles = top.map { it.itemId }.filter { it in shop.catalogue || shop.catalogue.isEmpty() },
                catalogue = shop.catalogue,
                autoListening = listen is ListenStatus.Listening || listen == ListenStatus.Starting,
                micConsent = c.micAllowed
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), local.value)

    init {
        viewModelScope.launch { repository.loadTopItems() }
        // A payment that arrives while the bill is being made, for the Manual on screen only.
        viewModelScope.launch { repository.state.collect { if (shown) takeOffered() else dropBilled() } }
    }

    /**
     * Told by the screen as it comes and goes. This ViewModel outlives its screen: in the Counter tab it stays while
     * Auto is on, and a payment it took then would sit on the next Manual bill.
     * - Hidden: a payment waiting on an empty bill is let go. A bill with items keeps its payment, unless the counter
     *   bills it meanwhile. When [toAuto] (the owner switched this tab to Auto), a late alert is let go as well, so the
     *   counter's "Add items" can open it in its own Manual.
     * - Shown again: whatever is still open is offered, as when Manual first opens.
     */
    fun shown(on: Boolean, toAuto: Boolean = false) {
        if (shown == on) return
        shown = on
        if (on) {
            dropBilled()
            takeOffered()
        } else {
            // One mic owner: Manual's "Say items" never stays open behind another screen or Auto.
            mic.close()
            changePayment { d -> d.payment.takeUnless { it is ManualPayment.Waiting && d.isEmpty } }
            if (toAuto) releaseLate()
        }
    }

    /**
     * A late alert only for the draft it is bound to (claimed here, or by this draft before); a waiting payment for an
     * open draft without one. Only while the owner is choosing the items: a bill being closed as cash, saved or done
     * never takes one it can't use, so the next bill can.
     */
    private fun takeOffered() {
        val now = local.value
        if (now.draft.payment != null || now.step != ManualStep.Building) return
        val offered = repository.claimHandoff(now.draft.id) ?: repository.paymentForManual() ?: return
        changePayment { it.payment ?: offered }
    }

    private fun releaseLate() {
        val now = local.value
        val late = now.draft.payment as? ManualPayment.Late ?: return
        if (!now.step.open) return
        changePayment { d -> d.payment.takeUnless { it == late } }
        repository.releaseHandoff(late.hash, now.draft.id)
    }

    /** The counter made a bill for this draft's payment while Manual was away: it is no longer this bill's. */
    private fun dropBilled() {
        val s = repository.state.value
        if (s.sale == null && s.queued == null) return
        changePayment { d -> d.payment.takeUnless { it is ManualPayment.Waiting && it.paymentId == s.payment?.paymentId } }
    }

    /** Only while the bill is open: never under a save on its way, or a bill already done. */
    private fun changePayment(next: (ManualDraft) -> ManualPayment?) = local.update { u ->
        if (u.step.open) u.copy(draft = u.draft.copy(payment = next(u.draft))) else u
    }

    private fun edit(change: (ManualDraft) -> ManualDraft) = local.update {
        it.copy(draft = change(it.draft).copy(stampedAt = null), undo = null)
    }

    override fun tap(itemId: String) = edit { it.add(itemId) }

    override fun takeOne(itemId: String) = edit { it.remove(itemId) }

    override fun setQty(itemId: String, qty: Int) = edit { it.setQty(itemId, qty) }

    /** Clearing the bill abandons a late alert on it: dropped and the owner told; other payments stay. */
    override fun clear() {
        abandonLate()
        edit { it.clear().let { d -> if (d.payment is ManualPayment.Late) d.copy(payment = null) else d } }
    }

    /** The draft holding a late alert is abandoned: the alert is dropped, never carried to another draft. */
    private fun abandonLate() {
        val u = local.value
        val late = u.draft.payment as? ManualPayment.Late ?: return
        if (u.step is ManualStep.Done) return // its bill was made
        repository.dropHandoff(late.hash)
    }

    /** An unclear pack, answered: applied at once, and can be taken back for 5 s. */
    override fun answer(itemId: String) {
        val before = local.value.draft
        local.update { it.copy(draft = it.draft.answer(itemId), undo = before) }
        undoJob?.cancel()
        undoJob =
            viewModelScope.launch {
                delay(com.teamterra.stockbridge.feature.counter.data.CounterRules.UNDO_MS)
                local.update { it.copy(undo = null) }
            }
    }

    override fun skipAsk() = edit { it.skipAsk() }

    override fun undoAnswer() {
        undoJob?.cancel()
        local.update { u -> u.undo?.let { u.copy(draft = it, undo = null) } ?: u }
    }

    override fun typeAmount(paise: Long) {
        // A typed amount replaces a held late alert: the alert is dropped, never posted.
        (local.value.draft.payment as? ManualPayment.Late)?.let { repository.dropHandoff(it.hash, told = false) }
        local.update { it.copy(draft = it.draft.copy(payment = ManualPayment.Typed(paise))) }
        saveUpi()
    }

    override fun saveUpi() = save(ManualClose.Upi)

    override fun askCash() {
        local.update { it.copy(step = ManualStep.CashConfirm) }
        viewModelScope.launch {
            val names = repository.khataNames()
            local.update { it.copy(khataNames = names) }
        }
    }

    override fun confirmCash(khataLabel: String?) {
        // Prices live in the shop's catalogue, merged into [ui]; the local state has none.
        val u = ui.value
        val total = u.draft.totalPaise(u::priceOf)
        if (total == null) {
            local.update { it.copy(step = ManualStep.Building, notice = ManualSave.TotalChanged) }
            return
        }
        save(ManualClose.Cash(total, khataLabel))
    }

    override fun backToItems() {
        local.update { it.copy(step = ManualStep.Building) }
        if (shown) takeOffered()
    }

    /** The next customer: a new, empty bill. */
    override fun next() {
        undoJob?.cancel()
        abandonLate()
        // A new customer: never the late alert of the bill before (it was used, or is dropped now).
        local.update { ManualUi(draft = newDraft(claim = false)) }
        // Another late alert the owner said yes to while that bill was on screen is this bill's, if no bill has it.
        if (shown) takeOffered()
    }

    override fun holdStart(hasPermission: Boolean) {
        hasMic = hasPermission
        // One mic owner: Auto's listening state lives in the combined [ui], not in the local state.
        if (ui.value.autoListening || !ui.value.micConsent) return
        local.update { it.copy(unread = null) }
        mic.press()
    }

    override fun holdEnd() = mic.release()

    private fun save(close: ManualClose) {
        val u = local.value
        if (u.step == ManualStep.Saving) return
        val draft = u.draft.copy(stampedAt = u.draft.stampedAt ?: System.currentTimeMillis())
        local.update { it.copy(step = ManualStep.Saving, notice = null, draft = draft) }
        viewModelScope.launch {
            val result = repository.saveManual(draft, close)
            local.update {
                when (result) {
                    is ManualSave.Saved, ManualSave.Queued, is ManualSave.PaymentTaken -> it.copy(step = ManualStep.Done(result))

                    // The draft stays: the owner can try again, type the amount or take cash.
                    ManualSave.PaymentDropped -> it.copy(step = ManualStep.Building, draft = it.draft.copy(payment = null), notice = result)

                    else -> it.copy(step = ManualStep.Building, notice = result)
                }
            }
        }
    }

    private fun heard(words: String, ticket: com.teamterra.stockbridge.feature.counter.data.AlertTicket) {
        // The draft the words were spoken for: a late answer never lands in a later draft (review of task 24).
        val draftId = local.value.draft.id
        viewModelScope.launch {
            if (!repository.isCurrent(ticket)) return@launch
            val r = repository.parseSpoken(words, ticket) ?: return@launch
            if (!repository.isCurrent(ticket) || local.value.draft.id != draftId) return@launch
            when (r) {
                is ApiResult.Ok -> {
                    val lines: List<ParsedLineOut> = r.value.lines
                    if (lines.isEmpty()) local.update { it.copy(unread = words) } else edit { it.addSpoken(lines) }
                }

                // Offline or refused: the words are shown, so the owner taps the items instead.
                else -> local.update { it.copy(unread = words) }
            }
        }
    }

    private fun newDraft(claim: Boolean): ManualDraft {
        val id = newId()
        val pay = (if (claim) repository.claimHandoff(id) else null) ?: repository.paymentForManual()
        return ManualDraft(id = id, payment = pay)
    }

    override fun onCleared() {
        // Back out of Manual: a late alert this draft held and didn't save is dropped, never offered to a later one.
        abandonLate()
        mic.close()
    }

    private companion object {
        const val STOP_MS = 5_000L

        fun newId(): String = UUID.randomUUID().toString()
    }
}
