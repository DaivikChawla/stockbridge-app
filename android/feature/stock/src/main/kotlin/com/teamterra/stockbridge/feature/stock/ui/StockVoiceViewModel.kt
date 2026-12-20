package com.teamterra.stockbridge.feature.stock.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.teamterra.stockbridge.core.model.api.CatalogueItemOut
import com.teamterra.stockbridge.core.model.api.Locale
import com.teamterra.stockbridge.core.network.auth.StoredSession
import com.teamterra.stockbridge.core.network.auth.TokenStore
import com.teamterra.stockbridge.core.network.http.ApiError
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.feature.counter.speech.HoldToTalkEngine
import com.teamterra.stockbridge.feature.counter.speech.SpeechEvent
import com.teamterra.stockbridge.feature.counter.speech.StopReason
import com.teamterra.stockbridge.feature.stock.data.StockIntakeApi
import com.teamterra.stockbridge.feature.stock.data.StockRepository
import com.teamterra.stockbridge.feature.stock.data.StockVoiceApi
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch

internal enum class VoiceError { ConsentRequired, NoRecognizer, MicPermission, ParseFailed, NoItems }

internal data class VoiceIntakeUi(
    val listening: Boolean = false,
    val parsing: Boolean = false,
    val partialText: String = "",
    val lastTranscript: String = "",
    val rows: List<VoiceDraftRow> = emptyList(),
    val error: VoiceError? = null
)

private fun StoredSession?.voiceOwnerShop(): String? = this?.takeIf {
    it.role.equals("shop_owner", ignoreCase = true)
}?.shopIds?.firstOrNull()

/**
 * In-app voice-note intake controller (p78).
 * Mic starts ONLY on explicit owner tap, never on screen entry. Reuses [HoldToTalkEngine] outside Counter/UPI.
 * Audio is never stored; transcripts are never logged; parsing writes zero stock.
 */
@HiltViewModel
class StockVoiceViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val voiceApi: StockVoiceApi,
    private val intakeApi: StockIntakeApi,
    private val tokens: TokenStore,
    private val stock: StockRepository
) : ViewModel() {
    @OptIn(ExperimentalCoroutinesApi::class)
    val available = tokens.session.transformLatest { session ->
        emit(false)
        val shop = session.voiceOwnerShop()
        if (session != null && shop != null) emit(voiceApi.available(session, shop))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), false)

    private val state = MutableStateFlow(VoiceIntakeUi())
    internal val ui = state.asStateFlow()

    private var engine: HoldToTalkEngine? = null
    private var listenJob: Job? = null
    private var catalogueCache: List<CatalogueItemOut> = emptyList()

    internal fun setCatalogue(items: List<CatalogueItemOut>) {
        catalogueCache = items
    }

    /** Explicit owner action to begin one-shot recording. */
    internal fun startListening(languageTag: String = "en-IN", locale: Locale = Locale.EN) {
        if (state.value.listening || state.value.parsing) return
        val oneShot = HoldToTalkEngine(context, languageTag)
        engine = oneShot
        state.value = state.value.copy(listening = true, partialText = "", error = null)
        listenJob = viewModelScope.launch {
            var heardFinal: String? = null
            var lastPartial = ""
            oneShot.events().collect { ev ->
                when (ev) {
                    is SpeechEvent.Partial -> {
                        if (ev.text.isNotBlank()) lastPartial = ev.text
                        state.value = state.value.copy(partialText = ev.text)
                    }

                    is SpeechEvent.Final -> heardFinal = ev.text

                    is SpeechEvent.Stopped -> {
                        val err = when (ev.reason) {
                            StopReason.RecognizerPermission -> VoiceError.MicPermission
                            StopReason.NoRecognizer -> VoiceError.NoRecognizer
                            else -> VoiceError.ParseFailed
                        }
                        state.value = state.value.copy(listening = false, partialText = "", error = err)
                    }

                    else -> Unit
                }
            }
            engine = null
            val finalText = heardFinal?.trim().takeUnless { it.isNullOrEmpty() } ?: lastPartial.trim()
            if (finalText.isNotEmpty()) {
                parseTranscript(finalText, locale)
            } else if (state.value.error == null) {
                state.value = state.value.copy(listening = false, partialText = "", error = VoiceError.NoItems)
            } else {
                state.value = state.value.copy(listening = false, partialText = "")
            }
        }
    }

    /** Owner tapped Stop (or released hold): request final text from the one-shot recognizer. */
    internal fun stopListening() {
        engine?.release()
    }

    internal fun updateTranscript(text: String) {
        state.value = state.value.copy(lastTranscript = text)
    }

    internal fun reparseTranscript(locale: Locale = Locale.EN) {
        val text = state.value.lastTranscript.trim()
        if (text.isEmpty() || state.value.parsing) return
        parseTranscript(text, locale, replaceExisting = true)
    }

    internal fun parseTranscript(text: String, locale: Locale = Locale.EN, replaceExisting: Boolean = false) {
        viewModelScope.launch {
            state.value = state.value.copy(
                listening = false,
                parsing = true,
                partialText = "",
                lastTranscript = text,
                error = null
            )
            val session = tokens.current()
            val shop = session.voiceOwnerShop()
            if (session == null || shop == null) {
                state.value = state.value.copy(parsing = false, error = VoiceError.ParseFailed)
                return@launch
            }
            when (val res = voiceApi.parse(session, shop, text, locale)) {
                is ApiResult.Ok -> {
                    val parsed = res.value.rows.orEmpty().map { VoiceDraftRow.fromApi(it, catalogueCache) }
                    val kept = if (replaceExisting) {
                        state.value.rows.filter { it.confirmedQty != null || it.sending }
                    } else {
                        state.value.rows
                    }
                    state.value = state.value.copy(
                        parsing = false,
                        rows = kept + parsed,
                        error = if (parsed.isEmpty()) VoiceError.NoItems else null
                    )
                }

                is ApiResult.Failure -> {
                    val code = (res.error as? ApiError.Http)?.code
                    val err = if (code == "consent_missing" || code == "consent_required") {
                        VoiceError.ConsentRequired
                    } else {
                        VoiceError.ParseFailed
                    }
                    state.value = state.value.copy(parsing = false, error = err)
                }
            }
        }
    }

    internal fun updateRow(rowId: String, transform: (VoiceDraftRow) -> VoiceDraftRow) {
        state.value = state.value.copy(
            rows = state.value.rows.map { row ->
                if (row.rowId != rowId || row.sending || row.confirmedQty != null) {
                    row
                } else {
                    val next = transform(row)
                    // Reset idempotency key only when the owner edits a non-retry draft.
                    if (row.error == IntakeError.Retry) {
                        row
                    } else {
                        next.copy(error = null, idempotencyKey = UUID.randomUUID().toString())
                    }
                }
            }
        )
    }

    internal fun removeRow(rowId: String) {
        state.value = state.value.copy(
            rows = state.value.rows.filterNot { it.rowId == rowId && !it.sending && it.error != IntakeError.Retry }
        )
    }

    /** Explicit owner confirmation for one ready row; reuses #137 atomic receipt endpoint and row idempotency key. */
    internal fun confirmRow(rowId: String) {
        val current = state.value.rows.firstOrNull { it.rowId == rowId } ?: return
        if (current.sending || current.confirmedQty != null) return
        val req = current.toRequest()
        if (req == null) {
            setRowResult(rowId, null, IntakeError.Fields)
            return
        }
        val key = current.idempotencyKey
        state.value = state.value.copy(
            rows = state.value.rows.map { if (it.rowId == rowId) it.copy(sending = true, error = null) else it }
        )
        viewModelScope.launch {
            val session = tokens.current()
            val shop = session.voiceOwnerShop()
            if (session == null || shop == null) {
                setRowResult(rowId, null, IntakeError.Retry)
                return@launch
            }
            when (val res = intakeApi.receive(session, shop, req, key)) {
                is ApiResult.Ok -> {
                    setRowResult(rowId, res.value.qty, null)
                    stock.refresh()
                }

                is ApiResult.Failure -> {
                    setRowResult(rowId, null, intakeErrorFor(res.error))
                }
            }
        }
    }

    private fun setRowResult(rowId: String, qty: Int?, error: IntakeError?) {
        state.value = state.value.copy(
            rows = state.value.rows.map { if (it.rowId == rowId) it.copy(sending = false, confirmedQty = qty, error = error) else it }
        )
    }

    override fun onCleared() {
        engine?.release()
        listenJob?.cancel()
        super.onCleared()
    }
}
