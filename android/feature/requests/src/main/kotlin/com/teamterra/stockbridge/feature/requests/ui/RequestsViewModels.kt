package com.teamterra.stockbridge.feature.requests.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.core.graphics.createBitmap
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.teamterra.stockbridge.core.data.network.NetworkMonitor
import com.teamterra.stockbridge.core.model.api.DocumentOut
import com.teamterra.stockbridge.core.network.auth.TokenStore
import com.teamterra.stockbridge.core.network.http.ApiError
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.feature.requests.data.AnswerResult
import com.teamterra.stockbridge.feature.requests.data.DeclineReason
import com.teamterra.stockbridge.feature.requests.data.InboxState
import com.teamterra.stockbridge.feature.requests.data.LocalAnswer
import com.teamterra.stockbridge.feature.requests.data.Offer
import com.teamterra.stockbridge.feature.requests.data.OfferRules
import com.teamterra.stockbridge.feature.requests.data.RequestsApi
import com.teamterra.stockbridge.feature.requests.data.RequestsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val STOP_MS = 5_000L

/** The inbox (the Requests tab). */
@HiltViewModel
class InboxViewModel
@Inject
constructor(private val repo: RequestsRepository, network: NetworkMonitor) : ViewModel() {
    val ui: StateFlow<InboxUi> =
        combine(repo.inbox, network.isOnline) { inbox, online -> InboxUi(inbox, online) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), InboxUi())

    fun refresh() {
        viewModelScope.launch { repo.refresh() }
    }

    fun noteSeen() = repo.noteSeen()
}

data class InboxUi(val inbox: InboxState = InboxState(), val online: Boolean = true)

/** One offer: the stock chit, the stepper and the answer. */
sealed interface OfferUi {
    data object Loading : OfferUi

    data object NotFound : OfferUi

    data object Failed : OfferUi

    data class Ready(val offer: Offer, val local: LocalAnswer?, val canAnswer: Boolean, val online: Boolean) : OfferUi
}

@HiltViewModel
class OfferViewModel
@Inject
constructor(
    savedState: SavedStateHandle,
    private val repo: RequestsRepository,
    private val tokens: TokenStore,
    network: NetworkMonitor
) : ViewModel() {
    private val requestId: String = checkNotNull(savedState["requestId"])
    private val fetched = MutableStateFlow<OfferUi>(OfferUi.Loading)
    private val result = MutableStateFlow<AnswerResult?>(null)

    /** What the last answer tap did (Closed shows "This offer changed"). */
    val answerResult: StateFlow<AnswerResult?> = result.asStateFlow()

    val ui: StateFlow<OfferUi> =
        combine(fetched, repo.inbox, network.isOnline) { f, inbox, online ->
            val held = inbox.offers[requestId]
            when {
                held != null -> OfferUi.Ready(held, inbox.local[requestId], inbox.canAnswer, online)
                f is OfferUi.Ready -> f.copy(canAnswer = inbox.canAnswer, online = online)
                else -> f
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), OfferUi.Loading)

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            fetched.value = OfferUi.Loading
            fetched.value =
                when (val r = repo.offer(requestId)) {
                    is ApiResult.Ok -> OfferUi.Ready(r.value, null, canAnswer = true, online = true)
                    is ApiResult.Failure -> if ((r.error as? ApiError.Http)?.status == NOT_FOUND) OfferUi.NotFound else OfferUi.Failed
                }
        }
    }

    /** Approve (all), Only N, or Decline (0, with an optional reason), for the login signed in on this phone. */
    fun answer(offer: Offer, acceptedQty: Int, reason: DeclineReason? = null) {
        viewModelScope.launch {
            val session = tokens.session.first() ?: return@launch
            result.value = repo.answer(session, offer, acceptedQty, reason)
        }
    }

    /** The offer in words, for Listen. */
    suspend fun spoken(): String? = (repo.message(requestId) as? ApiResult.Ok)?.value?.text

    private companion object {
        const val NOT_FOUND = 404
    }
}

/** Recent offers: every answered or closed offer, with the drafts it made. */
sealed interface HistoryUi {
    data object Loading : HistoryUi

    data object Failed : HistoryUi

    data class Ready(val offers: List<Offer>, val documents: Map<String, DocumentOut>) : HistoryUi
}

@HiltViewModel
class HistoryViewModel
@Inject
constructor(private val api: RequestsApi, private val tokens: TokenStore) : ViewModel() {
    private val state = MutableStateFlow<HistoryUi>(HistoryUi.Loading)
    val ui: StateFlow<HistoryUi> = state.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            val shop = tokens.session.first()?.shopIds?.firstOrNull()
            if (shop == null) {
                state.value = HistoryUi.Failed
                return@launch
            }
            state.value = HistoryUi.Loading
            val offers = api.list(shop, all = true)
            val docs = api.documents(shop)
            state.value =
                if (offers is ApiResult.Ok) {
                    val byId = (docs as? ApiResult.Ok)?.value?.items?.associateBy { it.id }.orEmpty()
                    HistoryUi.Ready(offers.value.items.map(OfferRules::fromRequest), byId)
                } else {
                    HistoryUi.Failed
                }
        }
    }
}

/** One draft's PDF, drawn page by page on the phone (no other app needed). */
sealed interface DocumentUi {
    data object Loading : DocumentUi

    data object Failed : DocumentUi

    data class Ready(val pages: List<Bitmap>) : DocumentUi
}

@HiltViewModel
class DocumentViewModel
@Inject
constructor(
    savedState: SavedStateHandle,
    private val api: RequestsApi,
    @param:ApplicationContext private val context: Context
) : ViewModel() {
    private val documentId: String = checkNotNull(savedState["documentId"])
    private val state = MutableStateFlow<DocumentUi>(DocumentUi.Loading)
    val ui: StateFlow<DocumentUi> = state.asStateFlow()

    /** Pages are drawn at this width in pixels (the screen's), so a big page never runs out of memory. */
    private var widthPx: Int = DEFAULT_WIDTH_PX

    fun load(width: Int) {
        if (state.value is DocumentUi.Ready || width <= 0) return
        widthPx = width
        viewModelScope.launch {
            state.value = DocumentUi.Loading
            state.value =
                when (val r = api.pdf(documentId)) {
                    is ApiResult.Ok -> withContext(Dispatchers.IO) { render(r.value) }?.let { DocumentUi.Ready(it) } ?: DocumentUi.Failed
                    is ApiResult.Failure -> DocumentUi.Failed
                }
        }
    }

    private fun render(bytes: ByteArray): List<Bitmap>? = runCatching {
        // PdfRenderer needs a file; it lives in the app's cache only while it is drawn.
        val file = File.createTempFile("draft", ".pdf", context.cacheDir)
        try {
            file.writeBytes(bytes)
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                PdfRenderer(fd).use { pdf ->
                    (0 until minOf(pdf.pageCount, MAX_PAGES)).map { i ->
                        pdf.openPage(i).use { page ->
                            val h = (widthPx.toLong() * page.height / page.width).toInt()
                            val bmp = createBitmap(widthPx, h)
                            bmp.eraseColor(android.graphics.Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            bmp
                        }
                    }
                }
            }
        } finally {
            file.delete()
        }
    }.getOrNull()

    private companion object {
        const val DEFAULT_WIDTH_PX = 1080
        const val MAX_PAGES = 8
    }
}
