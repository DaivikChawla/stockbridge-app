package com.teamterra.stockbridge.feature.stock.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Base64
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.teamterra.stockbridge.core.model.api.CatalogueItemOut
import com.teamterra.stockbridge.core.network.auth.StoredSession
import com.teamterra.stockbridge.core.network.auth.TokenStore
import com.teamterra.stockbridge.core.network.http.ApiError
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.feature.stock.data.StockBillPhotoApi
import com.teamterra.stockbridge.feature.stock.data.StockIntakeApi
import com.teamterra.stockbridge.feature.stock.data.StockRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.ByteArrayOutputStream
import java.io.File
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

internal enum class BillPhotoError { OcrUnavailable, InvalidImage, ParseFailed, NoItems }

internal data class BillPhotoUi(
    val busy: Boolean = false,
    val invoiceRef: String = "",
    val invoiceDate: String = "",
    val supplierName: String = "",
    val duplicateInvoice: Boolean = false,
    val duplicateReviewed: Boolean = false,
    val rows: List<BillPhotoDraftRow> = emptyList(),
    val error: BillPhotoError? = null,
    val invoiceRecorded: Boolean = false
)

private fun StoredSession?.billOwnerShop(): String? = this?.takeIf {
    it.role.equals("shop_owner", ignoreCase = true)
}?.shopIds?.firstOrNull()

/**
 * Purchase bill photo intake controller (p79).
 * Images are encoded in memory, sent once to extract drafts, and discarded immediately.
 * Nothing is written to stock until the owner confirms each row explicitly.
 */
@HiltViewModel
class StockBillPhotoViewModel @Inject constructor(
    private val billApi: StockBillPhotoApi,
    private val intakeApi: StockIntakeApi,
    private val tokens: TokenStore,
    private val stock: StockRepository
) : ViewModel() {
    @OptIn(ExperimentalCoroutinesApi::class)
    val available = tokens.session.transformLatest { session ->
        emit(false)
        val shop = session.billOwnerShop()
        if (session != null && shop != null) emit(billApi.available(session, shop))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), false)

    private val state = MutableStateFlow(BillPhotoUi())
    internal val ui = state.asStateFlow()
    private var catalogueCache: List<CatalogueItemOut> = emptyList()
    private var invoiceRecordKey: String = UUID.randomUUID().toString()

    internal fun setCatalogue(items: List<CatalogueItemOut>) {
        catalogueCache = items
    }

    internal fun submitBitmap(bitmap: Bitmap) {
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 85, stream)
        val b64 = Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
        extractFromBase64(b64)
    }

    internal fun submitImageUri(context: Context, uri: Uri, tempFile: File? = null) {
        if (state.value.busy) {
            tempFile?.delete()
            return
        }
        state.value = state.value.copy(busy = true, error = null)
        viewModelScope.launch {
            val encoded = try {
                withContext(Dispatchers.IO) {
                    BillImageEncoder.encodeUriToJpegBase64(context.applicationContext, uri)
                }
            } finally {
                tempFile?.delete()
            }
            if (encoded == null) {
                state.value = state.value.copy(busy = false, error = BillPhotoError.InvalidImage)
                return@launch
            }
            extractFromBase64Internal(encoded)
        }
    }

    internal fun extractFromBase64(imageBase64: String) {
        if (state.value.busy) return
        state.value = state.value.copy(busy = true, error = null)
        viewModelScope.launch {
            extractFromBase64Internal(imageBase64)
        }
    }

    private suspend fun extractFromBase64Internal(imageBase64: String) {
        val session = tokens.current()
        val shop = session.billOwnerShop()
        if (session == null || shop == null) {
            state.value = state.value.copy(busy = false, error = BillPhotoError.ParseFailed)
            return
        }
        when (val res = billApi.extractImage(session, shop, imageBase64)) {
            is ApiResult.Ok -> {
                val out = res.value
                if (out.ocrStatus == "unavailable") {
                    state.value = state.value.copy(busy = false, error = BillPhotoError.OcrUnavailable)
                    return
                }
                val mapped = out.rows.orEmpty().map { BillPhotoDraftRow.fromApi(it, catalogueCache) }
                invoiceRecordKey = UUID.randomUUID().toString()
                state.value = BillPhotoUi(
                    busy = false,
                    invoiceRef = out.invoiceRef.orEmpty(),
                    invoiceDate = out.invoiceDate.orEmpty(),
                    supplierName = out.supplierName.orEmpty(),
                    duplicateInvoice = out.duplicateInvoice,
                    duplicateReviewed = false,
                    rows = mapped,
                    error = if (mapped.isEmpty()) BillPhotoError.NoItems else null
                )
            }

            is ApiResult.Failure -> {
                val code = (res.error as? ApiError.Http)?.code
                val err = if (code == "invalid_image") BillPhotoError.InvalidImage else BillPhotoError.ParseFailed
                state.value = state.value.copy(busy = false, error = err)
            }
        }
    }

    internal fun setDuplicateReviewed(reviewed: Boolean) {
        state.value = state.value.copy(duplicateReviewed = reviewed)
    }

    internal fun updateHeaderRef(ref: String) {
        state.value = state.value.copy(invoiceRef = ref)
    }

    internal fun updateRow(rowId: String, transform: (BillPhotoDraftRow) -> BillPhotoDraftRow) {
        state.value = state.value.copy(
            rows = state.value.rows.map { row ->
                if (row.rowId != rowId || row.sending || row.confirmedQty != null || row.error == IntakeError.Retry) {
                    row
                } else {
                    transform(row).copy(error = null, idempotencyKey = UUID.randomUUID().toString())
                }
            }
        )
    }

    internal fun applyPackDateText(rowId: String, text: String) {
        viewModelScope.launch {
            val session = tokens.current() ?: return@launch
            val shop = session.billOwnerShop() ?: return@launch
            val res = billApi.parsePackDate(session, shop, text)
            if (res is ApiResult.Ok) {
                val p = res.value
                updateRow(rowId) { row ->
                    row.copy(
                        batch = p.batchCode ?: row.batch,
                        expiry = p.expiryOn ?: row.expiry,
                        expiryHint = p.expiryHint ?: row.expiryHint
                    )
                }
            }
        }
    }

    internal fun removeRow(rowId: String) {
        state.value = state.value.copy(
            rows = state.value.rows.filterNot { it.rowId == rowId && !it.sending && it.error != IntakeError.Retry }
        )
    }

    internal fun confirmRow(rowId: String) {
        val snapshot = state.value
        val row = snapshot.rows.firstOrNull { it.rowId == rowId } ?: return
        if (row.sending || row.confirmedQty != null) return
        val req = row.toRequest(snapshot.duplicateInvoice, snapshot.duplicateReviewed)
        if (req == null) {
            setRowResult(rowId, null, IntakeError.Fields)
            return
        }
        val key = row.idempotencyKey
        state.value = state.value.copy(
            rows = state.value.rows.map { if (it.rowId == rowId) it.copy(sending = true, error = null) else it }
        )
        viewModelScope.launch {
            val session = tokens.current()
            val shop = session.billOwnerShop()
            if (session == null || shop == null) {
                setRowResult(rowId, null, IntakeError.Retry)
                return@launch
            }
            when (val res = intakeApi.receive(session, shop, req, key)) {
                is ApiResult.Ok -> {
                    setRowResult(rowId, res.value.qty, null)
                    stock.refresh()
                    val ref = state.value.invoiceRef.trim()
                    if (ref.isNotEmpty() && !state.value.invoiceRecorded) {
                        val confirmedCount = state.value.rows.count { it.confirmedQty != null }.coerceAtLeast(1)
                        val rec = billApi.recordInvoice(session, shop, ref, confirmedCount, invoiceRecordKey)
                        if (rec is ApiResult.Ok) {
                            state.value = state.value.copy(invoiceRecorded = true)
                        }
                    }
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
}
