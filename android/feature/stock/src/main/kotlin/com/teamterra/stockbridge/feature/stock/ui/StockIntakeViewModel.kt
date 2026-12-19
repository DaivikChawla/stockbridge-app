package com.teamterra.stockbridge.feature.stock.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.teamterra.stockbridge.core.model.api.CatalogueItemOut
import com.teamterra.stockbridge.core.model.api.StockIntakeIn
import com.teamterra.stockbridge.core.network.auth.StoredSession
import com.teamterra.stockbridge.core.network.auth.TokenStore
import com.teamterra.stockbridge.core.network.http.ApiError
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.feature.stock.data.StockIntakeApi
import com.teamterra.stockbridge.feature.stock.data.StockRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch

private const val MAX_QTY = 100_000
private const val MAX_MONEY_PAISE = 2_000_000_000
private val decimalMoney = Regex("[0-9]+(?:\\.[0-9]{1,2})?")

internal data class IntakeDraft(
    val pack: CatalogueItemOut? = null,
    val qty: String = "",
    val mrp: String = "",
    val cost: String = "",
    val batch: String = "",
    val expiry: String = ""
) {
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

    private fun asPaise(text: String): Int? {
        val amount = text.trim().replace(',', '.')
        if (amount.length > 12 || !decimalMoney.matches(amount)) return null
        return amount.toBigDecimal().movePointRight(2).toLong()
            .takeIf { it in 0..MAX_MONEY_PAISE.toLong() }?.toInt()
    }
}

internal enum class IntakeError { Fields, Expired, ExpiryMismatch, Pack, Retry }

internal data class IntakeUi(
    val loading: Boolean = true,
    val loadFailed: Boolean = false,
    val catalogue: List<CatalogueItemOut> = emptyList(),
    val draft: IntakeDraft = IntakeDraft(),
    val picking: Boolean = true,
    val review: StockIntakeIn? = null,
    val error: IntakeError? = null,
    val sending: Boolean = false,
    val received: Int? = null
)

private fun StoredSession?.ownerShop(): String? = this?.takeIf { it.role.equals("shop_owner", ignoreCase = true) }?.shopIds?.firstOrNull()

@HiltViewModel
class StockIntakeViewModel @Inject constructor(
    private val api: StockIntakeApi,
    private val tokens: TokenStore,
    private val stock: StockRepository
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
        state.value = state.value.copy(review = request, error = if (request == null) IntakeError.Fields else null)
    }

    internal fun editReview() {
        if (state.value.sending || state.value.error == IntakeError.Retry) return
        key = null
        state.value = state.value.copy(review = null, error = null)
    }

    internal fun confirm() {
        val draft = state.value.review ?: return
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
            val result = api.receive(session, shop, draft, receiptKey)
            if (tokens.current() != session) {
                state.value = IntakeUi(loading = false, loadFailed = true)
                return@launch
            }
            when (result) {
                is ApiResult.Ok -> {
                    state.value = state.value.copy(sending = false, received = result.value.qty)
                    stock.refresh()
                }

                is ApiResult.Failure -> {
                    val error = when ((result.error as? ApiError.Http)?.code) {
                        "intake_pack_unavailable", "intake_mrp_mismatch" -> IntakeError.Pack
                        "intake_expiry_mismatch" -> IntakeError.ExpiryMismatch
                        "intake_expired" -> IntakeError.Expired
                        else -> IntakeError.Retry
                    }
                    state.value = state.value.copy(sending = false, error = error)
                }
            }
        }
    }
}
