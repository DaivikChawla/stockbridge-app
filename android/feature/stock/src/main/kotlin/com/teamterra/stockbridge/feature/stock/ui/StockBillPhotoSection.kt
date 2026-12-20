package com.teamterra.stockbridge.feature.stock.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import com.teamterra.stockbridge.core.designsystem.component.ButtonKind
import com.teamterra.stockbridge.core.designsystem.component.PaperChit
import com.teamterra.stockbridge.core.designsystem.component.StockbridgeButton
import com.teamterra.stockbridge.core.designsystem.component.StockbridgePreviews
import com.teamterra.stockbridge.core.designsystem.component.formatRupees
import com.teamterra.stockbridge.core.designsystem.component.ledgerPaper
import com.teamterra.stockbridge.core.designsystem.component.paperFieldColors
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.model.api.CatalogueItemOut
import com.teamterra.stockbridge.feature.stock.R
import java.io.File
import java.math.BigDecimal

/**
 * Purchase bill photo capture & review card inside Stock → + Add stock (p79).
 * Off unless both manual and bill photo flags are enabled on the server.
 */
@Composable
internal fun StockBillPhotoSection(
    ui: BillPhotoUi,
    catalogue: List<CatalogueItemOut>,
    onImageUri: (Uri, File?) -> Unit,
    onHeaderRef: (String) -> Unit,
    onDuplicateReviewed: (Boolean) -> Unit,
    onUpdateRow: (String, (BillPhotoDraftRow) -> BillPhotoDraftRow) -> Unit,
    onRemoveRow: (String) -> Unit,
    onConfirmRow: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val spacing = StockbridgeTheme.spacing
    var pendingCapture by remember { mutableStateOf<Pair<File, Uri>?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { captured ->
        val current = pendingCapture
        pendingCapture = null
        if (current != null) {
            if (captured) {
                onImageUri(current.second, current.first)
            } else {
                current.first.delete()
            }
        }
    }
    val pickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            onImageUri(uri, null)
        }
    }

    PaperChit(modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.s)) {
            Text(stringResource(R.string.bill_photo_heading), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.bill_photo_disclosure), style = MaterialTheme.typography.bodySmall)

            FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.s)) {
                StockbridgeButton(
                    stringResource(R.string.bill_photo_camera),
                    onClick = {
                        val capture = BillImageEncoder.createTempCameraCapture(context)
                        if (capture != null) {
                            pendingCapture = capture
                            cameraLauncher.launch(capture.second)
                        }
                    },
                    enabled = !ui.busy,
                    kind = ButtonKind.Outlined
                )
                StockbridgeButton(
                    stringResource(R.string.bill_photo_picker),
                    onClick = {
                        pickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    enabled = !ui.busy,
                    kind = ButtonKind.Outlined
                )
            }

            if (ui.busy) {
                Text(
                    stringResource(R.string.bill_photo_reading),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                )
            }

            val errRes = when (ui.error) {
                BillPhotoError.OcrUnavailable -> R.string.bill_photo_err_unavailable
                BillPhotoError.InvalidImage -> R.string.bill_photo_err_invalid
                BillPhotoError.ParseFailed -> R.string.bill_photo_err_parse
                BillPhotoError.NoItems -> R.string.bill_photo_err_empty
                null -> null
            }
            errRes?.let {
                Text(
                    stringResource(it),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                )
            }

            if (ui.rows.isNotEmpty() || ui.invoiceRef.isNotBlank() || ui.supplierName.isNotBlank()) {
                HorizontalDivider(color = StockbridgeTheme.colors.rule)
                if (ui.supplierName.isNotBlank()) {
                    Text(stringResource(R.string.bill_photo_supplier, ui.supplierName), style = MaterialTheme.typography.bodyMedium)
                }
                if (ui.invoiceDate.isNotBlank()) {
                    Text(stringResource(R.string.bill_photo_date, ui.invoiceDate), style = MaterialTheme.typography.bodySmall)
                }
                BillField(R.string.bill_photo_invoice_ref, ui.invoiceRef, true) { onHeaderRef(it) }

                if (ui.duplicateInvoice) {
                    Text(
                        stringResource(R.string.bill_photo_duplicate_warning),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = ui.duplicateReviewed, onCheckedChange = onDuplicateReviewed)
                        Text(stringResource(R.string.bill_photo_duplicate_ack), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            ui.rows.forEach { row ->
                HorizontalDivider(color = StockbridgeTheme.colors.rule)
                BillPhotoRowEditor(
                    row = row,
                    catalogue = catalogue,
                    duplicateInvoice = ui.duplicateInvoice,
                    duplicateReviewed = ui.duplicateReviewed,
                    onUpdate = { transform -> onUpdateRow(row.rowId, transform) },
                    onRemove = { onRemoveRow(row.rowId) },
                    onConfirm = { onConfirmRow(row.rowId) }
                )
            }
        }
    }
}

@Composable
private fun BillPhotoRowEditor(
    row: BillPhotoDraftRow,
    catalogue: List<CatalogueItemOut>,
    duplicateInvoice: Boolean,
    duplicateReviewed: Boolean,
    onUpdate: ((BillPhotoDraftRow) -> BillPhotoDraftRow) -> Unit,
    onRemove: () -> Unit,
    onConfirm: () -> Unit
) {
    val spacing = StockbridgeTheme.spacing
    val confirmed = row.confirmedQty
    if (confirmed != null) {
        Text(
            pluralStringResource(R.plurals.stock_intake_added, confirmed, confirmed),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        )
        return
    }
    val byId = catalogue.associateBy { it.id }
    val locked = row.sending || row.error == IntakeError.Retry
    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        val pack = row.pack
        val issues = row.issues(duplicateInvoice, duplicateReviewed)
        FieldIssue(issues.issue<IntakeIssue.DuplicateReview>())
        Text(
            if (pack != null) {
                stringResource(R.string.stock_intake_pack_name, pack.name, pack.pack)
            } else {
                row.lineLabel.ifBlank { stringResource(R.string.bill_photo_row_title) }
            },
            style = MaterialTheme.typography.titleSmall
        )
        if (row.orderedQty.isNotBlank()) {
            Text(stringResource(R.string.bill_photo_ordered_note, row.orderedQty, row.unitKind), style = MaterialTheme.typography.bodySmall)
            if (row.receivedQty.isBlank() && row.unitKind == "packs" && !locked) {
                StockbridgeButton(
                    stringResource(R.string.bill_photo_use_ordered, row.orderedQty),
                    onClick = {
                        onUpdate { it.copy(receivedQty = it.orderedQty, uncertainFields = it.uncertainFields - "received_qty") }
                    },
                    kind = ButtonKind.Outlined
                )
            }
        }
        if (pack == null || row.candidates.size > 1) {
            Text(stringResource(R.string.bill_photo_pick_pack), style = MaterialTheme.typography.bodySmall)
            val candidateItems = row.candidates.mapNotNull(byId::get)
            var packQuery by rememberSaveable(row.rowId) { mutableStateOf("") }
            if (candidateItems.isEmpty()) {
                BillField(R.string.bill_photo_search_pack, packQuery, !locked) { packQuery = it }
            }
            val options = if (candidateItems.isNotEmpty()) {
                candidateItems
            } else {
                val q = packQuery.trim()
                catalogue.filter { item ->
                    q.isEmpty() || listOf(item.name, item.pack).plus(item.aliases).plus(item.localNames.values.flatten())
                        .any { it.contains(q, ignoreCase = true) }
                }.take(8)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                options.forEach { option ->
                    StockbridgeButton(
                        stringResource(R.string.stock_intake_pack_option, option.name, option.pack, formatRupees(option.mrpPaise.toLong())),
                        onClick = {
                            onUpdate {
                                it.copy(
                                    pack = option,
                                    mrp = BigDecimal.valueOf(option.mrpPaise.toLong(), 2).stripTrailingZeros().toPlainString(),
                                    uncertainFields = it.uncertainFields - "item_id"
                                )
                            }
                        },
                        enabled = !locked,
                        kind = if (pack?.id == option.id) ButtonKind.Filled else ButtonKind.Outlined
                    )
                }
            }
        }
        FieldIssue(issues.issue<IntakeIssue.Pack>())
        BillField(R.string.bill_photo_received_qty, row.receivedQty, !locked, KeyboardType.Number) { v ->
            onUpdate { it.copy(receivedQty = v, uncertainFields = it.uncertainFields - "received_qty") }
        }
        FieldIssue(issues.issue<IntakeIssue.Qty>())
        BillField(R.string.stock_intake_mrp, row.mrp, !locked, KeyboardType.Decimal) { v ->
            onUpdate { it.copy(mrp = v, uncertainFields = it.uncertainFields - "mrp_paise") }
        }
        FieldIssue(issues.mrp())
        BillField(R.string.bill_photo_gross_cost, row.grossCost, !locked, KeyboardType.Decimal) { v ->
            onUpdate { it.copy(grossCost = v) }
        }
        BillField(R.string.bill_photo_discount_pct, row.discountPct, !locked, KeyboardType.Decimal) { v ->
            onUpdate { it.copy(discountPct = v) }
        }
        BillField(R.string.bill_photo_discount_rs, row.discountRs, !locked, KeyboardType.Decimal) { v ->
            onUpdate { it.copy(discountRs = v) }
        }
        row.netCostPaise()?.let { net ->
            Text(stringResource(R.string.bill_photo_net_cost, formatRupees(net.toLong())), style = MaterialTheme.typography.bodySmall)
        }
        FieldIssue(issues.issue<IntakeIssue.Cost>())
        BillField(R.string.stock_intake_batch, row.batch, !locked) { v ->
            onUpdate { it.copy(batch = v) }
        }
        FieldIssue(issues.issue<IntakeIssue.Batch>())
        if (row.batch.isBlank() || row.expiry.isBlank()) {
            Text(stringResource(R.string.bill_photo_pack_date_hint), style = MaterialTheme.typography.bodySmall)
        }
        row.expiryHint?.takeIf { row.expiry.isBlank() }?.let { hint ->
            Text(stringResource(R.string.bill_photo_expiry_hint, hint), style = MaterialTheme.typography.bodySmall)
        }
        BillField(R.string.stock_intake_expiry, row.expiry, !locked) { v ->
            onUpdate { it.copy(expiry = v, uncertainFields = it.uncertainFields - "expiry_on") }
        }
        FieldIssue(issues.issue<IntakeIssue.Expiry>())
        if (row.error == IntakeError.Changed) {
            Text(stringResource(R.string.stock_intake_changed_error), color = MaterialTheme.colorScheme.error)
        }
        if (!locked) {
            StockbridgeButton(stringResource(R.string.bill_photo_remove), onClick = onRemove, kind = ButtonKind.Text)
        }
        val actionLabel = when {
            row.sending -> R.string.stock_intake_sending
            row.error == IntakeError.Retry -> R.string.stock_intake_retry
            else -> R.string.stock_intake_confirm
        }
        StockbridgeButton(
            stringResource(actionLabel),
            onClick = onConfirm,
            enabled = !row.sending && issues.isEmpty(),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun BillField(label: Int, value: String, enabled: Boolean, type: KeyboardType = KeyboardType.Text, change: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = change,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(label)) },
        colors = paperFieldColors(),
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = type)
    )
}

@StockbridgePreviews
@Composable
private fun BillPhotoPreview() {
    val lays = CatalogueItemOut("lays_10", "Lay's", "₹10 pack", "snacks", 1000, 90, emptyList(), emptyMap(), true)
    val row = BillPhotoDraftRow(
        candidates = listOf("lays_10"),
        pack = lays,
        orderedQty = "24",
        receivedQty = "24",
        mrp = "10",
        grossCost = "8",
        discountPct = "5",
        batch = "B24",
        expiry = "2027-03-15",
        lineLabel = "Lay's ₹10 pack"
    )
    StockbridgeTheme {
        Column(Modifier.ledgerPaper().padding(StockbridgeTheme.spacing.gutter)) {
            StockBillPhotoSection(
                ui = BillPhotoUi(
                    invoiceRef = "INV-SYN-2026-0042",
                    invoiceDate = "2026-12-19",
                    supplierName = "Sample Wholesale Co.",
                    rows = listOf(row)
                ),
                catalogue = listOf(lays),
                onImageUri = { _, _ -> },
                onHeaderRef = {},
                onDuplicateReviewed = {},
                onUpdateRow = { _, _ -> },
                onRemoveRow = {},
                onConfirmRow = {}
            )
        }
    }
}
