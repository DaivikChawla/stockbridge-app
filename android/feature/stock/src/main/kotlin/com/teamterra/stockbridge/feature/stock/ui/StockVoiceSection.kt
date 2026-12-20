package com.teamterra.stockbridge.feature.stock.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.core.content.ContextCompat
import com.teamterra.stockbridge.core.designsystem.component.ButtonKind
import com.teamterra.stockbridge.core.designsystem.component.PaperChit
import com.teamterra.stockbridge.core.designsystem.component.StockbridgeButton
import com.teamterra.stockbridge.core.designsystem.component.StockbridgePreviews
import com.teamterra.stockbridge.core.designsystem.component.formatRupees
import com.teamterra.stockbridge.core.designsystem.component.ledgerPaper
import com.teamterra.stockbridge.core.designsystem.component.paperFieldColors
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.model.api.CatalogueItemOut
import com.teamterra.stockbridge.core.model.api.Locale
import com.teamterra.stockbridge.feature.stock.R
import java.math.BigDecimal

/**
 * Explicit tap-to-record voice-note intake panel inside Stock → + Add stock (p78).
 * Never auto-starts the mic. Only shown when both manual and voice intake flags are enabled on the server.
 */
@Composable
internal fun StockVoiceSection(
    ui: VoiceIntakeUi,
    catalogue: List<CatalogueItemOut>,
    onStart: (String, Locale) -> Unit,
    onStop: () -> Unit,
    onTranscriptChange: (String) -> Unit = {},
    onReparse: (Locale) -> Unit = {},
    onUpdateRow: (String, (VoiceDraftRow) -> VoiceDraftRow) -> Unit,
    onRemoveRow: (String) -> Unit,
    onConfirmRow: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val spacing = StockbridgeTheme.spacing
    val isHindi = LocalConfiguration.current.locales[0]?.language == "hi"
    val langTag = if (isHindi) "hi-IN" else "en-IN"
    val apiLocale = if (isHindi) Locale.HI else Locale.EN

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) onStart(langTag, apiLocale)
    }

    PaperChit(modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.s)) {
            Text(stringResource(R.string.voice_intake_heading), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.voice_intake_disclosure), style = MaterialTheme.typography.bodySmall)

            when {
                ui.listening -> {
                    Text(
                        stringResource(R.string.voice_intake_listening),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                    if (ui.partialText.isNotBlank()) {
                        Text(ui.partialText, style = MaterialTheme.typography.bodyMedium)
                    }
                    StockbridgeButton(
                        stringResource(R.string.voice_intake_stop),
                        onClick = onStop,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                ui.parsing -> Text(
                    stringResource(R.string.voice_intake_parsing),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                )

                else -> StockbridgeButton(
                    stringResource(R.string.voice_intake_record),
                    onClick = {
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (granted) onStart(langTag, apiLocale) else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    kind = ButtonKind.Outlined,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (!ui.listening && ui.lastTranscript.isNotBlank()) {
                OutlinedTextField(
                    value = ui.lastTranscript,
                    onValueChange = onTranscriptChange,
                    enabled = !ui.parsing,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.voice_intake_heard_label)) },
                    colors = paperFieldColors(),
                    maxLines = 3
                )
                StockbridgeButton(
                    stringResource(R.string.voice_intake_reparse),
                    onClick = { onReparse(apiLocale) },
                    enabled = !ui.parsing && ui.lastTranscript.isNotBlank(),
                    kind = ButtonKind.Outlined,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            val errRes = when (ui.error) {
                VoiceError.ConsentRequired -> R.string.voice_intake_err_consent
                VoiceError.MicPermission -> R.string.voice_intake_err_permission
                VoiceError.NoRecognizer -> R.string.voice_intake_err_no_recognizer
                VoiceError.NoItems -> R.string.voice_intake_err_no_items
                VoiceError.ParseFailed -> R.string.voice_intake_err_parse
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

            ui.rows.forEach { row ->
                HorizontalDivider(color = StockbridgeTheme.colors.rule)
                VoiceDraftRowEditor(
                    row = row,
                    catalogue = catalogue,
                    onUpdate = { transform -> onUpdateRow(row.rowId, transform) },
                    onRemove = { onRemoveRow(row.rowId) },
                    onConfirm = { onConfirmRow(row.rowId) }
                )
            }
        }
    }
}

@Composable
private fun VoiceDraftRowEditor(
    row: VoiceDraftRow,
    catalogue: List<CatalogueItemOut>,
    onUpdate: ((VoiceDraftRow) -> VoiceDraftRow) -> Unit,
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
        val pack = row.draft.pack
        val issues = row.issues()
        Text(
            if (pack != null) {
                stringResource(R.string.stock_intake_pack_name, pack.name, pack.pack)
            } else {
                row.spokenLabel.ifBlank { stringResource(R.string.voice_intake_draft_row) }
            },
            style = MaterialTheme.typography.titleSmall
        )

        if (pack == null || row.candidates.size > 1) {
            Text(stringResource(R.string.voice_intake_pick_pack), style = MaterialTheme.typography.bodySmall)
            val candidateItems = row.candidates.mapNotNull(byId::get)
            var packQuery by rememberSaveable(row.rowId) { mutableStateOf("") }
            if (candidateItems.isEmpty()) {
                VoiceField(R.string.voice_intake_search_pack, packQuery, !locked) { packQuery = it }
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
                                    draft = it.draft.copy(
                                        pack = option,
                                        mrp = BigDecimal.valueOf(option.mrpPaise.toLong(), 2).stripTrailingZeros().toPlainString()
                                    ),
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

        if (row.unitKind == "cases") {
            VoiceField(R.string.voice_intake_cases, row.cases, !locked, KeyboardType.Number) { v ->
                onUpdate { it.copy(cases = v) }
            }
            VoiceField(R.string.voice_intake_units_per_case, row.unitsPerCase, !locked, KeyboardType.Number) { v ->
                onUpdate { it.copy(unitsPerCase = v) }
            }
            row.effectiveQtyText().toIntOrNull()?.let { total ->
                Text(stringResource(R.string.voice_intake_total_packs, total), style = MaterialTheme.typography.bodySmall)
            }
        } else {
            VoiceField(R.string.stock_intake_qty, row.draft.qty, !locked, KeyboardType.Number) { v ->
                onUpdate { it.copy(draft = it.draft.copy(qty = v)) }
            }
        }
        FieldIssue(issues.issue<IntakeIssue.UnitsPerCase>() ?: issues.issue<IntakeIssue.Qty>())

        VoiceField(R.string.stock_intake_mrp, row.draft.mrp, !locked, KeyboardType.Decimal) { v ->
            onUpdate { it.copy(draft = it.draft.copy(mrp = v), uncertainFields = it.uncertainFields - "mrp_paise") }
        }
        FieldIssue(issues.mrp())
        VoiceField(R.string.stock_intake_cost, row.draft.cost, !locked, KeyboardType.Decimal) { v ->
            onUpdate { it.copy(draft = it.draft.copy(cost = v)) }
        }
        FieldIssue(issues.issue<IntakeIssue.Cost>())
        VoiceField(R.string.stock_intake_batch, row.draft.batch, !locked) { v ->
            onUpdate { it.copy(draft = it.draft.copy(batch = v)) }
        }
        FieldIssue(issues.issue<IntakeIssue.Batch>())
        row.expiryHint?.takeIf { row.draft.expiry.isBlank() }?.let { hint ->
            Text(stringResource(R.string.voice_intake_expiry_hint, hint), style = MaterialTheme.typography.bodySmall)
        }
        VoiceField(R.string.stock_intake_expiry, row.draft.expiry, !locked) { v ->
            onUpdate { it.copy(draft = it.draft.copy(expiry = v), uncertainFields = it.uncertainFields - "expiry_on") }
        }
        FieldIssue(issues.issue<IntakeIssue.Expiry>())
        val rowErr = when (row.error) {
            IntakeError.Pack -> R.string.stock_intake_pack_error
            IntakeError.ExpiryMismatch -> R.string.stock_intake_expiry_conflict
            IntakeError.Expired -> R.string.stock_intake_expired_error
            IntakeError.Changed -> R.string.stock_intake_changed_error
            IntakeError.Retry -> R.string.stock_intake_retry_error
            IntakeError.Fields -> R.string.stock_intake_fields_error
            IntakeError.Workbook -> R.string.stock_excel_invalid
            null -> null
        }
        rowErr?.let {
            Text(
                stringResource(it),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
        }

        if (!locked) {
            StockbridgeButton(
                stringResource(R.string.voice_intake_remove),
                onClick = onRemove,
                kind = ButtonKind.Text
            )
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
private fun VoiceField(label: Int, value: String, enabled: Boolean, type: KeyboardType = KeyboardType.Text, change: (String) -> Unit) {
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
private fun VoiceDraftPreview() {
    val lays = CatalogueItemOut("lays_10", "Lay's", "₹10 pack", "snacks", 1000, 90, emptyList(), emptyMap(), true)
    val rows = listOf(
        VoiceDraftRow(
            candidates = listOf("lays_10"),
            draft = IntakeDraft(lays, "24", "10", "8", "B24", "2027-03-15"),
            unitKind = "cases",
            cases = "2",
            unitsPerCase = "12",
            spokenLabel = "Lay's ₹10 pack"
        ),
        VoiceDraftRow(
            candidates = listOf("lays_10"),
            draft = IntakeDraft(lays, "12", "10", "", "B25", ""),
            expiryHint = "2027-05",
            spokenLabel = "Lay's ₹10 pack"
        )
    )
    StockbridgeTheme {
        Column(Modifier.ledgerPaper().padding(StockbridgeTheme.spacing.gutter)) {
            StockVoiceSection(
                ui = VoiceIntakeUi(rows = rows),
                catalogue = listOf(lays),
                onStart = { _, _ -> },
                onStop = {},
                onUpdateRow = { _, _ -> },
                onRemoveRow = {},
                onConfirmRow = {}
            )
        }
    }
}
