package com.teamterra.stockbridge.feature.books.khata

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.teamterra.stockbridge.core.data.outbox.Outbox
import com.teamterra.stockbridge.core.data.outbox.OutboxKind
import com.teamterra.stockbridge.core.data.outbox.OutboxScope
import com.teamterra.stockbridge.core.model.api.KhataBook
import com.teamterra.stockbridge.core.model.api.KhataCreate
import com.teamterra.stockbridge.core.model.api.KhataParsed
import com.teamterra.stockbridge.core.network.StockbridgeJson
import com.teamterra.stockbridge.core.network.auth.TokenStore
import com.teamterra.stockbridge.core.network.http.ApiError
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.feature.books.BooksApi
import com.teamterra.stockbridge.feature.counter.ManualMic
import com.teamterra.stockbridge.feature.counter.MicState
import com.teamterra.stockbridge.feature.counter.SpeechEngines
import com.teamterra.stockbridge.feature.counter.data.CounterRepository
import com.teamterra.stockbridge.feature.counter.speech.StopReason
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** How the book was loaded. [NotOurs]: the server said 404 (a JanAI Café helper, or another shop's login). */
enum class KhataLoad { Loading, Ready, Failed, NotOurs }

/** What happened to an entry the owner saved. */
enum class SaveState { Saving, Saved, Queued, Failed }

/** The hold-to-say path: the mic, then the server reading the words back, then the owner's tap. */
sealed interface Voice {
    data object Idle : Voice

    data object Checking : Voice

    data class Listening(val partial: String? = null) : Voice

    data object Reading : Voice

    /** Read back and waiting for the owner's Save. Nothing is written yet. */
    data class Heard(val parsed: KhataParsed) : Voice

    data object NotUnderstood : Voice

    data object Offline : Voice

    data class Blocked(val reason: StopReason) : Voice

    data object Failed : Voice
}

data class KhataUi(
    val load: KhataLoad = KhataLoad.Loading,
    val book: KhataBook? = null,
    val voice: Voice = Voice.Idle,
    val save: SaveState? = null
)

/**
 * Saves one entry: straight to the server with a fresh key; with no network it goes into the outbox under the same
 * key (the server may have it already), so an udhar written at the counter is never lost.
 */
class KhataWriter(private val api: BooksApi, private val outbox: Outbox) {
    suspend fun add(shopId: String, body: KhataCreate): SaveState {
        val key = UUID.randomUUID().toString()
        return when (val r = api.addKhata(shopId, body, key)) {
            is ApiResult.Ok -> SaveState.Saved

            is ApiResult.Failure ->
                if (r.error is ApiError.Offline || r.error is ApiError.Timeout) {
                    val json = StockbridgeJson.encodeToString(KhataCreate.serializer(), body)
                    outbox.enqueue(OutboxKind.Khata, BooksApi.khataPath(shopId), json, OutboxScope.shop(shopId), idempotencyKey = key)
                        ?.let { SaveState.Queued } ?: SaveState.Failed
                } else {
                    SaveState.Failed
                }
        }
    }
}

private fun loadOf(r: ApiResult.Failure): KhataLoad =
    if ((r.error as? ApiError.Http)?.status == HTTP_NOT_FOUND) KhataLoad.NotOurs else KhataLoad.Failed

private const val HTTP_NOT_FOUND = 404

/** The khata list (task 23): what each customer owes, a new entry by tap or by voice. */
@HiltViewModel
class KhataViewModel
@Inject
constructor(
    private val api: BooksApi,
    private val tokens: TokenStore,
    outbox: Outbox,
    counter: CounterRepository,
    engines: SpeechEngines
) : ViewModel() {
    private val writer = KhataWriter(api, outbox)
    private val state = MutableStateFlow(KhataUi())
    val ui: StateFlow<KhataUi> = state.asStateFlow()

    // The same gate as Manual: Android's permission, then the server's microphone yes for this login and shop.
    private var hasMic = false
    private val mic =
        ManualMic(
            scope = viewModelScope,
            micStart = { counter.micStart(hasMic) },
            isCurrent = counter::isCurrent,
            newEngine = engines::holdToTalk,
            onState = ::micState,
            onWords = { words, _ -> heard(words) }
        )

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val shop = tokens.current()?.shopIds?.firstOrNull()
            if (shop == null) {
                state.update { it.copy(load = KhataLoad.NotOurs) }
                return@launch
            }
            if (state.value.book == null) state.update { it.copy(load = KhataLoad.Loading) }
            when (val r = api.khata(shop)) {
                is ApiResult.Ok -> state.update { it.copy(load = KhataLoad.Ready, book = r.value) }
                is ApiResult.Failure -> state.update { it.copy(load = if (it.book != null) KhataLoad.Ready else loadOf(r)) }
            }
        }
    }

    /** A typed entry, or the read-back of what was said ([source] "voice"). */
    fun add(label: String, signedPaise: Long, source: String = "tap") {
        val name = label.trim()
        if (name.isEmpty() || signedPaise == 0L) return
        viewModelScope.launch {
            val shop = tokens.current()?.shopIds?.firstOrNull() ?: return@launch
            // A typed save closes the sheet too: a read-back still in flight must not land after it.
            parse?.cancel()
            state.update { it.copy(save = SaveState.Saving) }
            val result = writer.add(shop, KhataCreate(name, signedPaise.toInt(), source = source))
            state.update { it.copy(save = result, voice = if (result == SaveState.Failed) it.voice else Voice.Idle) }
            if (result == SaveState.Saved) refresh()
        }
    }

    fun saveHeard() {
        val heard = state.value.voice as? Voice.Heard ?: return
        add(heard.parsed.customerLabel, heard.parsed.amountPaise.toLong(), source = "voice")
    }

    fun dismissVoice() {
        parse?.cancel()
        mic.close()
        state.update { it.copy(voice = Voice.Idle) }
    }

    fun clearSave() = state.update { it.copy(save = null) }

    fun holdStart(hasPermission: Boolean) {
        parse?.cancel()
        hasMic = hasPermission
        mic.press()
    }

    fun holdEnd() = mic.release()

    private fun micState(m: MicState) {
        state.update {
            // The mic going idle never hides a read-back the owner has not answered yet.
            val busy = it.voice is Voice.Reading || it.voice is Voice.Heard || it.voice is Voice.NotUnderstood || it.voice is Voice.Offline
            when (m) {
                MicState.Idle -> if (busy) it else it.copy(voice = Voice.Idle)
                MicState.Checking -> it.copy(voice = Voice.Checking)
                is MicState.Listening -> it.copy(voice = Voice.Listening(m.partial))
                is MicState.Blocked -> it.copy(voice = Voice.Blocked(m.reason))
            }
        }
    }

    /** The read-back in flight; a dismissed sheet or a new recording cancels it so a late answer never lands. */
    private var parse: Job? = null

    private fun heard(words: String) {
        parse?.cancel()
        parse = viewModelScope.launch {
            val shop = tokens.current()?.shopIds?.firstOrNull() ?: return@launch
            state.update { it.copy(voice = Voice.Reading) }
            val v =
                when (val r = api.parseKhata(shop, words)) {
                    is ApiResult.Ok -> Voice.Heard(r.value)
                    is ApiResult.Failure -> voiceOf(r.error)
                }
            state.update { it.copy(voice = v) }
        }
    }

    override fun onCleared() {
        mic.close()
    }
}

/** A refused read-back in the terms the sheet needs. */
internal fun voiceOf(e: ApiError): Voice = when {
    e is ApiError.Offline || e is ApiError.Timeout -> Voice.Offline
    e is ApiError.Http && e.code == "not_understood" -> Voice.NotUnderstood
    e is ApiError.Http && e.code == "consent_missing" -> Voice.Blocked(StopReason.NoConsent)
    else -> Voice.Failed
}

data class CustomerUi(
    val label: String,
    val load: KhataLoad = KhataLoad.Loading,
    val book: KhataBook? = null,
    val save: SaveState? = null,
    val reminded: Boolean = false
) {
    val due: Long get() = book?.let { KhataMath.dueOf(it, label) } ?: 0L

    val lines: List<LedgerLine> get() = book?.let { KhataMath.ledger(it.entries, label) } ?: emptyList()
}

/** One customer's ledger: dated lines, Got paid (the full due prefilled) and a Simulated reminder. */
@HiltViewModel
class KhataCustomerViewModel
@Inject
constructor(
    savedState: SavedStateHandle,
    private val api: BooksApi,
    private val tokens: TokenStore,
    outbox: Outbox
) : ViewModel() {
    private val writer = KhataWriter(api, outbox)
    private val state = MutableStateFlow(CustomerUi(savedState.get<String>("label").orEmpty()))
    val ui: StateFlow<CustomerUi> = state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val shop = tokens.current()?.shopIds?.firstOrNull()
            if (shop == null) {
                state.update { it.copy(load = KhataLoad.NotOurs) }
                return@launch
            }
            when (val r = api.khata(shop, state.value.label)) {
                is ApiResult.Ok -> state.update { it.copy(load = KhataLoad.Ready, book = r.value) }
                is ApiResult.Failure -> state.update { it.copy(load = if (it.book != null) KhataLoad.Ready else loadOf(r)) }
            }
        }
    }

    fun gotPaid(paise: Long) = write(KhataMath.signed(paise, Direction.Paid))

    fun udhar(paise: Long) = write(KhataMath.signed(paise, Direction.Udhar))

    private fun write(signed: Long?) {
        signed ?: return
        viewModelScope.launch {
            val shop = tokens.current()?.shopIds?.firstOrNull() ?: return@launch
            state.update { it.copy(save = SaveState.Saving) }
            val result = writer.add(shop, KhataCreate(state.value.label, signed.toInt()))
            state.update { it.copy(save = result) }
            if (result == SaveState.Saved) refresh()
        }
    }

    /** WhatsApp is Simulated in the prototype: nothing is sent, and the screen says so. */
    fun remind() = state.update { it.copy(reminded = true) }

    fun clearSave() = state.update { it.copy(save = null) }
}
