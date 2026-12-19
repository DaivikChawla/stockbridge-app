package com.teamterra.stockbridge.feature.stock.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.teamterra.stockbridge.core.model.api.CatalogueItemOut
import com.teamterra.stockbridge.core.model.api.StockIntakeIn
import com.teamterra.stockbridge.core.network.auth.StoredSession
import com.teamterra.stockbridge.core.network.auth.TokenStore
import com.teamterra.stockbridge.core.network.http.ApiError
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.core.network.http.map
import com.teamterra.stockbridge.feature.stock.data.StockIntakeApi
import com.teamterra.stockbridge.feature.stock.data.StockRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val WORKBOOK_LIMIT = 512 * 1024
private const val MAX_QTY = 100_000

internal data class IntakeDraft(
    val pack: CatalogueItemOut? = null,
    val qty: String = "",
    val mrp: String = "",
    val cost: String = "",
    val batch: String = "",
    val expiry: String = ""
) {
    /** Every field that keeps this draft from a valid request, in screen order (empty when [request] is non-null). */
    fun issues(): List<IntakeIssue> = listOfNotNull(
        IntakeIssue.Pack.takeIf { pack == null },
        IntakeIssue.Qty.takeIf { qty.trim().toIntOrNull()?.takeIf { it in 1..MAX_QTY } == null },
        mrpIssue(mrp, pack),
        IntakeIssue.Cost.takeIf { moneyPaise(cost) == null },
        batchIssue(batch),
        expiryIssue(expiry)
    )

    fun request(): StockIntakeIn? {
        val product = pack ?: return null
        val quantity = qty.trim().toIntOrNull()?.takeIf { it in 1..MAX_QTY } ?: return null
        val printedMrp = asPaise(mrp)?.takeIf { it == product.mrpPaise } ?: return null
        val purchaseCost = asPaise(cost) ?: return null
        val batchCode = batch.trim().takeIf { it.isNotEmpty() && it.length <= 40 } ?: return null
        val expiryDate = try {
            LocalDate.parse(expiry.trim())
        } catch (_: DateTimeParseException) {
            return null
        }
        if (expiryDate.year !in 1..9999) return null
        return StockIntakeIn(product.id, batchCode, expiryDate.toString(), quantity, printedMrp, purchaseCost)
    }

    private fun asPaise(text: String): Int? = moneyPaise(text)
}

internal enum class IntakeError { Fields, Expired, ExpiryMismatch, Pack, Changed, Retry, Workbook }

/**
 * What a failed send means for the row. Only an answer that may not have reached the server (no network, a timeout, a
 * 5xx, a conflict still in flight) is [IntakeError.Retry], which keeps the same key and locks the row so a resend
 * can't add the stock twice. Any other refusal (401, 403, 404, 422) added nothing, so the owner can edit and go back.
 */
internal fun intakeErrorFor(error: ApiError): IntakeError {
    if (error is ApiError.Unauthorized) return IntakeError.Fields
    val http = error as? ApiError.Http ?: return IntakeError.Retry
    return when (http.code) {
        "intake_pack_unavailable", "intake_mrp_mismatch" -> IntakeError.Pack
        "intake_expiry_mismatch" -> IntakeError.ExpiryMismatch
        "intake_expired" -> IntakeError.Expired
        "route_changed", "conflict" -> IntakeError.Changed
        else -> if (http.status in 400..499 && http.status !in setOf(408, 409, 429)) IntakeError.Fields else IntakeError.Retry
    }
}

internal data class IntakeUi(
    val loading: Boolean = true,
    val loadFailed: Boolean = false,
    val catalogue: List<CatalogueItemOut> = emptyList(),
    val draft: IntakeDraft = IntakeDraft(),
    val picking: Boolean = true,
    val review: StockIntakeIn? = null,
    val error: IntakeError? = null,
    val sending: Boolean = false,
    val received: Int? = null,
    val workbook: List<IntakeDraft> = emptyList(),
    val editingRow: Int? = null,
    val failedRow: Int? = null
)

private fun StoredSession?.ownerShop(): String? = this?.takeIf { it.role.equals("shop_owner", ignoreCase = true) }?.shopIds?.firstOrNull()

@HiltViewModel
class StockIntakeViewModel @Inject constructor(
    private val api: StockIntakeApi,
    private val tokens: TokenStore,
    private val stock: StockRepository,
    @ApplicationContext private val context: Context
) : ViewModel() {
    @OptIn(ExperimentalCoroutinesApi::class)
    val available = tokens.session.transformLatest { session ->
        emit(false)
        val shop = session.ownerShop()
        if (session != null && shop != null) emit(api.available(session, shop))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), false)

    private val state = MutableStateFlow(IntakeUi())
    internal val ui = state.asStateFlow()
    private var editingSession: StoredSession? = null
    private var key: String? = null
    private var catalogueRequested = false

    internal fun start() {
        if (!catalogueRequested) load()
    }

    internal fun load() {
        catalogueRequested = true
        viewModelScope.launch {
            state.value = state.value.copy(loading = true, loadFailed = false)
            val session = tokens.current()
            if (session.ownerShop() == null || session == null) {
                state.value = IntakeUi(loading = false, loadFailed = true)
                return@launch
            }
            val result = api.catalogue(session)
            if (tokens.current() != session) {
                state.value = IntakeUi(loading = false, loadFailed = true)
                return@launch
            }
            editingSession = session
            state.value = when (result) {
                is ApiResult.Ok -> IntakeUi(loading = false, catalogue = result.value)
                is ApiResult.Failure -> IntakeUi(loading = false, loadFailed = true)
            }
        }
    }

    internal fun importWorkbook(uri: Uri) {
        val session = editingSession ?: return
        val shop = session.ownerShop() ?: return
        if (state.value.loading || state.value.sending) return
        state.value = state.value.copy(loading = true, error = null)
        viewModelScope.launch {
            val bytes = withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        val buffer = ByteArray(WORKBOOK_LIMIT + 1)
                        var size = 0
                        while (size < buffer.size) {
                            val read = input.read(buffer, size, buffer.size - size)
                            if (read <= 0) break
                            size += read
                        }
                        buffer.copyOf(size).takeIf { size in 1..WORKBOOK_LIMIT }
                    }
                } catch (_: IOException) {
                    null
                } catch (_: SecurityException) {
                    null
                }
            }
            val result = if (bytes != null && tokens.current() == session) api.workbook(session, shop, bytes) else null
            if (tokens.current() != session) {
                state.value = IntakeUi(loading = false, loadFailed = true)
                return@launch
            }
            val current = state.value
            state.value = if (result is ApiResult.Ok) {
                val packs = current.catalogue.associateBy { it.id }
                current.copy(
                    loading = false,
                    picking = false,
                    workbook = result.value.map { row ->
                        val pack = packs[row.itemId] ?: current.catalogue.singleOrNull {
                            it.name.equals(row.itemId, ignoreCase = true) ||
                                "${it.name} ${it.pack}".equals(row.itemId, ignoreCase = true)
                        }
                        IntakeDraft(pack, row.qty, row.mrp, row.purchaseCost, row.batchCode, row.expiryOn)
                    },
                    editingRow = null
                )
            } else {
                current.copy(loading = false, error = IntakeError.Workbook)
            }
        }
    }

    internal fun editRow(index: Int) {
        if (state.value.sending || state.value.error == IntakeError.Retry) return
        val row = state.value.workbook[index]
        state.value = state.value.copy(editingRow = index, draft = row, picking = false, error = null, failedRow = null)
    }

    internal fun cancelRow() {
        state.value = state.value.copy(editingRow = null, picking = false, error = null)
    }

    internal fun removeRow(index: Int) {
        val rows = state.value.workbook.toMutableList().apply { removeAt(index) }
        state.value = state.value.copy(workbook = rows, draft = IntakeDraft(), picking = rows.isEmpty(), error = null, failedRow = null)
    }

    internal fun pick() {
        state.value = state.value.copy(picking = true, error = null)
    }

    internal fun cancelPick() {
        state.value = state.value.copy(picking = false)
    }

    internal fun select(pack: CatalogueItemOut) {
        val current = state.value.draft
        val draft = if (current.pack?.id == pack.id) {
            current
        } else if (state.value.editingRow != null) {
            current.copy(pack = pack)
        } else {
            IntakeDraft(
                pack = pack,
                mrp = BigDecimal.valueOf(pack.mrpPaise.toLong(), 2).stripTrailingZeros().toPlainString()
            )
        }
        state.value = state.value.copy(draft = draft, picking = false, error = null)
    }

    internal fun edit(draft: IntakeDraft) {
        state.value = state.value.copy(draft = draft, error = null)
    }

    internal fun review() {
        val request = state.value.draft.request()
        val index = state.value.editingRow
        if (index != null) {
            val rows = state.value.workbook.toMutableList().apply { set(index, state.value.draft) }
            state.value = state.value.copy(workbook = rows, editingRow = null, picking = false, error = null)
        } else {
            state.value = state.value.copy(review = request, error = if (request == null) IntakeError.Fields else null)
        }
    }

    internal fun editReview() {
        if (state.value.sending || state.value.error == IntakeError.Retry) return
        key = null
        state.value = state.value.copy(review = null, error = null)
    }

    internal fun confirm() {
        val current = state.value
        val draft = current.review
        val rows = current.workbook.mapNotNull { it.request() }
        if (draft == null && (rows.isEmpty() || rows.size != current.workbook.size)) return
        val session = editingSession ?: return
        val shop = session.ownerShop() ?: return
        if (state.value.sending || state.value.received != null) return
        val receiptKey = key ?: UUID.randomUUID().toString().also { key = it }
        state.value = state.value.copy(sending = true, error = null)
        viewModelScope.launch {
            if (tokens.current() != session) {
                state.value = IntakeUi(loading = false, loadFailed = true)
                return@launch
            }
            val result = if (draft != null) {
                api.receive(session, shop, draft, receiptKey).map { it.qty }
            } else {
                api.receiveBatch(session, shop, rows, receiptKey).map { it.qty }
            }
            if (tokens.current() != session) {
                state.value = IntakeUi(loading = false, loadFailed = true)
                return@launch
            }
            when (result) {
                is ApiResult.Ok -> {
                    state.value = state.value.copy(sending = false, received = result.value)
                    stock.refresh()
                }

                is ApiResult.Failure -> {
                    val error = intakeErrorFor(result.error)
                    val failedRow = (result.error as? ApiError.Http)?.problem?.detail?.toIntOrNull()
                    if (error != IntakeError.Retry && draft == null) key = null
                    state.value = state.value.copy(sending = false, error = error, failedRow = failedRow)
                }
            }
        }
    }
}
