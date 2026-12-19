package com.teamterra.stockbridge.feature.stock.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.teamterra.stockbridge.core.designsystem.component.ButtonKind
import com.teamterra.stockbridge.core.designsystem.component.ErrorState
import com.teamterra.stockbridge.core.designsystem.component.LedgerMargin
import com.teamterra.stockbridge.core.designsystem.component.LoadingState
import com.teamterra.stockbridge.core.designsystem.component.PaperChit
import com.teamterra.stockbridge.core.designsystem.component.StockbridgeButton
import com.teamterra.stockbridge.core.designsystem.component.StockbridgePreviews
import com.teamterra.stockbridge.core.designsystem.component.formatRupees
import com.teamterra.stockbridge.core.designsystem.component.ledgerPaper
import com.teamterra.stockbridge.core.designsystem.component.paperFieldColors
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.model.api.CatalogueItemOut
import com.teamterra.stockbridge.core.model.api.StockIntakeIn
import com.teamterra.stockbridge.core.ui.SbTopBar
import com.teamterra.stockbridge.feature.stock.R
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun StockIntakeRoute(onBack: () -> Unit, vm: StockIntakeViewModel = hiltViewModel(), billVm: StockBillPhotoViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val billAvailable by billVm.available.collectAsStateWithLifecycle()
    val billUi by billVm.ui.collectAsStateWithLifecycle()
    LaunchedEffect(vm) { vm.start() }
    LaunchedEffect(ui.catalogue) { billVm.setCatalogue(ui.catalogue) }
    val editBack = ui.review != null && ui.received == null && ui.error != IntakeError.Retry
    val pickBack = ui.picking && ui.draft.pack != null
    val back = when {
        editBack -> vm::editReview
        pickBack -> vm::cancelPick
        else -> onBack
    }
    BackHandler(enabled = ui.sending || editBack || pickBack) {
        if (!ui.sending) back()
    }
    Scaffold(topBar = { SbTopBar(stringResource(R.string.stock_intake_title), onBack = back.takeUnless { ui.sending }) }) { padding ->
        val spacing = StockbridgeTheme.spacing
        val content = Modifier.fillMaxSize().ledgerPaper().padding(padding)
            .padding(start = LedgerMargin.contentStart, end = spacing.gutter).imePadding()
        when {
            ui.loading -> LoadingState(content)

            ui.loadFailed -> ErrorState(
                stringResource(R.string.stock_failed_title),
                stringResource(R.string.stock_intake_load_failed),
                content,
                vm::load
            )

            ui.picking -> if (billAvailable && billUi.rows.isNotEmpty()) {
                Column(
                    content.verticalScroll(rememberScrollState()).padding(vertical = spacing.m),
                    verticalArrangement = Arrangement.spacedBy(spacing.m)
                ) {
                    StockBillPhotoSection(
                        ui = billUi,
                        catalogue = ui.catalogue,
                        onBitmap = billVm::submitBitmap,
                        onImageBase64 = billVm::extractFromBase64,
                        onHeaderRef = billVm::updateHeaderRef,
                        onDuplicateReviewed = billVm::setDuplicateReviewed,
                        onUpdateRow = billVm::updateRow,
                        onRemoveRow = billVm::removeRow,
                        onConfirmRow = billVm::confirmRow
                    )
                }
            } else {
                Column(content, verticalArrangement = Arrangement.spacedBy(spacing.m)) {
                    if (billAvailable) {
                        StockBillPhotoSection(
                            ui = billUi,
                            catalogue = ui.catalogue,
                            onBitmap = billVm::submitBitmap,
                            onImageBase64 = billVm::extractFromBase64,
                            onHeaderRef = billVm::updateHeaderRef,
                            onDuplicateReviewed = billVm::setDuplicateReviewed,
                            onUpdateRow = billVm::updateRow,
                            onRemoveRow = billVm::removeRow,
                            onConfirmRow = billVm::confirmRow,
                            modifier = Modifier.padding(top = spacing.m)
                        )
                    }
                    PackPicker(ui.catalogue, Modifier.weight(1f).fillMaxWidth(), vm::select)
                }
            }

            else -> Column(
                content.verticalScroll(rememberScrollState()).padding(vertical = spacing.l),
                verticalArrangement = Arrangement.spacedBy(spacing.m)
            ) {
                val received = ui.received
                val review = ui.review
                when {
                    received != null -> {
                        Text(
                            pluralStringResource(R.plurals.stock_intake_added, received, received),
                            style = MaterialTheme.typography.headlineSmall,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                        )
                        StockbridgeButton(stringResource(R.string.stock_intake_back), onBack)
                    }

                    review != null -> ReviewDraft(ui, review, vm::editReview, vm::confirm)

                    else -> IntakeFields(ui.draft, ui.error, vm::pick, vm::edit, vm::review)
                }
            }
        }
    }
}

@Composable
private fun PackPicker(catalogue: List<CatalogueItemOut>, modifier: Modifier, select: (CatalogueItemOut) -> Unit) {
    var search by rememberSaveable { mutableStateOf("") }
    val query = search.trim()
    val matches = catalogue.filter { pack ->
        query.isEmpty() || listOf(pack.name, pack.pack).plus(pack.aliases).plus(pack.localNames.values.flatten())
            .any { it.contains(query, ignoreCase = true) }
    }
    val spacing = StockbridgeTheme.spacing
    Column(modifier.padding(top = spacing.l), verticalArrangement = Arrangement.spacedBy(spacing.m)) {
        IntakeField(R.string.stock_intake_search, search, { search = it })
        if (matches.isEmpty()) Text(stringResource(R.string.stock_intake_no_packs))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(spacing.s)) {
            items(matches, key = { it.id }) { pack ->
                StockbridgeButton(
                    stringResource(R.string.stock_intake_pack_option, pack.name, pack.pack, formatRupees(pack.mrpPaise.toLong())),
                    onClick = { select(pack) },
                    modifier = Modifier.fillMaxWidth(),
                    kind = ButtonKind.Outlined
                )
            }
        }
    }
}

@Composable
private fun IntakeFields(draft: IntakeDraft, error: IntakeError?, pick: () -> Unit, edit: (IntakeDraft) -> Unit, review: () -> Unit) {
    val pack = draft.pack ?: return
    Text(stringResource(R.string.stock_intake_pack_name, pack.name, pack.pack), style = MaterialTheme.typography.titleLarge)
    StockbridgeButton(stringResource(R.string.stock_intake_change_pack), pick, kind = ButtonKind.Outlined)
    IntakeField(R.string.stock_intake_qty, draft.qty, { edit(draft.copy(qty = it)) }, KeyboardType.Number)
    IntakeField(R.string.stock_intake_mrp, draft.mrp, { edit(draft.copy(mrp = it)) }, KeyboardType.Decimal)
    IntakeField(R.string.stock_intake_cost, draft.cost, { edit(draft.copy(cost = it)) }, KeyboardType.Decimal)
    IntakeField(R.string.stock_intake_batch, draft.batch, { edit(draft.copy(batch = it)) })
    IntakeField(R.string.stock_intake_expiry, draft.expiry, { edit(draft.copy(expiry = it)) })
    if (error == IntakeError.Fields) ErrorText(R.string.stock_intake_fields_error)
    StockbridgeButton(stringResource(R.string.stock_intake_review), review, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun ReviewDraft(ui: IntakeUi, draft: StockIntakeIn, edit: () -> Unit, confirm: () -> Unit) {
    val pack = ui.draft.pack ?: return
    val spacing = StockbridgeTheme.spacing
    val expiry = LocalDate.parse(draft.expiryOn).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
    PaperChit(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.s)) {
            Text(stringResource(R.string.stock_intake_review), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.stock_intake_pack_name, pack.name, pack.pack))
            ReceiptValue(R.string.stock_intake_qty, draft.qty.toString())
            ReceiptValue(R.string.stock_intake_mrp, formatRupees(draft.mrpPaise.toLong()))
            ReceiptValue(R.string.stock_intake_cost, formatRupees(draft.purchaseCostPaise.toLong()))
            ReceiptValue(R.string.stock_intake_batch, draft.batchCode)
            ReceiptValue(R.string.stock_intake_expiry_label, expiry)
        }
    }
    val message = when (ui.error) {
        IntakeError.Pack -> R.string.stock_intake_pack_error
        IntakeError.ExpiryMismatch -> R.string.stock_intake_expiry_conflict
        IntakeError.Expired -> R.string.stock_intake_expired_error
        IntakeError.Retry -> R.string.stock_intake_retry_error
        else -> null
    }
    message?.let { ErrorText(it) }
    if (ui.error != IntakeError.Retry) {
        StockbridgeButton(
            stringResource(R.string.stock_intake_edit),
            edit,
            enabled = !ui.sending,
            kind = ButtonKind.Outlined,
            modifier = Modifier.fillMaxWidth()
        )
    }
    val action = when {
        ui.sending -> R.string.stock_intake_sending
        ui.error == IntakeError.Retry -> R.string.stock_intake_retry
        else -> R.string.stock_intake_confirm
    }
    StockbridgeButton(stringResource(action), confirm, enabled = !ui.sending, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun ReceiptValue(label: Int, value: String) {
    Text(stringResource(R.string.stock_intake_fact, stringResource(label), value))
}

@Composable
private fun ErrorText(message: Int) {
    Text(
        stringResource(message),
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    )
}

@Composable
private fun IntakeField(label: Int, value: String, change: (String) -> Unit, type: KeyboardType = KeyboardType.Text) {
    OutlinedTextField(
        value,
        change,
        Modifier.fillMaxWidth(),
        label = { Text(stringResource(label)) },
        colors = paperFieldColors(),
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = type)
    )
}

@StockbridgePreviews
@Composable
private fun IntakeReviewPreview() {
    val pack = CatalogueItemOut("lays_10", "Lay's", "₹10 pack", "snacks", 1000, 90, emptyList(), emptyMap(), true)
    val draft = IntakeDraft(pack, "12", "10", "8", "B24", "2027-03-01")
    StockbridgeTheme {
        Column(
            Modifier.ledgerPaper().padding(StockbridgeTheme.spacing.gutter),
            verticalArrangement = Arrangement.spacedBy(StockbridgeTheme.spacing.m)
        ) {
            ReviewDraft(IntakeUi(picking = false, draft = draft), requireNotNull(draft.request()), {}, {})
        }
    }
}
