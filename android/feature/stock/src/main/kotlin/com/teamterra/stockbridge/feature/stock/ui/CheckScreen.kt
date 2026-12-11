package com.teamterra.stockbridge.feature.stock.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.teamterra.stockbridge.core.designsystem.R as DsR
import com.teamterra.stockbridge.core.designsystem.component.ButtonKind
import com.teamterra.stockbridge.core.designsystem.component.EmptyState
import com.teamterra.stockbridge.core.designsystem.component.ErrorState
import com.teamterra.stockbridge.core.designsystem.component.LoadingState
import com.teamterra.stockbridge.core.designsystem.component.StatusTag
import com.teamterra.stockbridge.core.designsystem.component.StepperShapes
import com.teamterra.stockbridge.core.designsystem.component.StockbridgeButton
import com.teamterra.stockbridge.core.designsystem.component.TagTone
import com.teamterra.stockbridge.core.designsystem.component.paperStepperColors
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.designsystem.theme.tabularFigures
import com.teamterra.stockbridge.core.model.api.StockCountStatus
import com.teamterra.stockbridge.core.ui.SbTopBar
import com.teamterra.stockbridge.feature.stock.R
import com.teamterra.stockbridge.feature.stock.data.CountResult
import com.teamterra.stockbridge.feature.stock.data.StockLoad
import kotlin.math.abs

/** The weekly stock check (DESIGN.md 07): pick a batch, count it, see the difference, save. */
@Composable
fun StockCheckRoute(onBack: () -> Unit, vm: StockCheckViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    StockCheckContent(ui, onBack, vm::select, vm::setCount, vm::save, vm::retry)
}

@Composable
fun StockCheckContent(
    ui: CheckUi,
    onBack: () -> Unit,
    onSelect: (String) -> Unit,
    onCount: (lotId: String, n: Int) -> Unit,
    onSave: (lotId: String) -> Unit,
    onRetry: () -> Unit = {}
) {
    val spacing = StockbridgeTheme.spacing
    Scaffold(topBar = { SbTopBar(stringResource(R.string.stock_check_title), onBack) }) { padding ->
        val current = ui.current
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(spacing.gutter),
            verticalArrangement = Arrangement.spacedBy(spacing.l)
        ) {
            if (ui.state.role.equals(HELPER, ignoreCase = true)) {
                StatusTag(
                    ui.who.helperOrg?.let { stringResource(R.string.stock_helper_mode, it) }
                        ?: stringResource(R.string.stock_helper_mode_plain),
                    TagTone.Info,
                    DsR.drawable.sb_ic_handshake
                )
            }
            when {
                ui.state.stock == null && ui.state.load == StockLoad.Failed ->
                    ErrorState(stringResource(R.string.stock_failed_title), stringResource(R.string.stock_failed_body), onRetry = onRetry)

                ui.state.stock == null -> LoadingState()

                current == null -> EmptyState(stringResource(R.string.stock_check_title), stringResource(R.string.stock_nothing_to_count))

                else -> {
                    BatchPicker(ui, onSelect)
                    Text(
                        stringResource(R.string.stock_counted),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics {
                            heading()
                        }
                    )
                    // Both carry the batch on screen, so a shelf reload between render and tap never moves a count.
                    Stepper(ui.shown) { n -> onCount(current.lot.lotId, n) }
                    Text(stringResource(R.string.stock_app_says, current.lot.qty), style = MaterialTheme.typography.bodyLarge)
                    val d = ui.difference
                    Text(
                        when {
                            d < 0 -> stringResource(R.string.stock_diff_fewer, abs(d))
                            d > 0 -> stringResource(R.string.stock_diff_more, d)
                            else -> stringResource(R.string.stock_diff_same)
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (d != 0) StockbridgeTheme.colors.munim else MaterialTheme.colorScheme.onBackground
                    )
                    StockbridgeButton(
                        stringResource(R.string.stock_save_count),
                        { onSave(current.lot.lotId) },
                        Modifier.fillMaxWidth(),
                        enabled = !ui.saving,
                        confirms = true
                    )
                    ui.result?.let { ResultLine(it) }
                }
            }
            if (ui.recent.isNotEmpty()) Recent(ui)
        }
    }
}

@Composable
private fun BatchPicker(ui: CheckUi, onSelect: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val current = ui.current ?: return
    val spacing = StockbridgeTheme.spacing
    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        Text(
            stringResource(R.string.stock_pick_batch),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics {
                heading()
            }
        )
        Box {
            StockbridgeButton(lotLine(current), { open = true }, Modifier.fillMaxWidth(), kind = ButtonKind.Outlined)
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                ui.lots.forEach { l ->
                    DropdownMenuItem(
                        text = { Text(lotLine(l)) },
                        onClick = {
                            open = false
                            onSelect(l.lot.lotId)
                        }
                    )
                }
            }
        }
    }
}

private fun lotLine(l: CountLot) = "${l.item.name} ${l.item.pack} · ${l.lot.batchCode} · ${shortDate(l.lot.expiryOn)}"

@Composable
private fun Stepper(n: Int, onCount: (Int) -> Unit) {
    val spacing = StockbridgeTheme.spacing
    val said = stringResource(R.string.stock_count_value, n)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        OutlinedIconButton(shapes = StepperShapes, colors = paperStepperColors(), onClick = {
            onCount(n - 1)
        }, enabled = n > 0, modifier = Modifier.size(spacing.xxxl + spacing.l)) {
            Icon(painterResource(DsR.drawable.sb_ic_remove), contentDescription = stringResource(R.string.stock_less))
        }
        Text(
            n.toString(),
            style = MaterialTheme.typography.displayLarge.tabularFigures(),
            textAlign = TextAlign.Center,
            modifier =
                Modifier.weight(1f).semantics {
                    contentDescription = said
                    liveRegion = LiveRegionMode.Polite
                }
        )
        OutlinedIconButton(shapes = StepperShapes, colors = paperStepperColors(), onClick = {
            onCount(n + 1)
        }, modifier = Modifier.size(spacing.xxxl + spacing.l)) {
            Icon(painterResource(DsR.drawable.sb_ic_add), contentDescription = stringResource(R.string.stock_more))
        }
    }
}

@Composable
private fun ResultLine(r: CountResult) {
    val (text, tone, icon) =
        when (r) {
            is CountResult.Applied -> Triple(
                stringResource(R.string.stock_result_applied, r.count.countedQty),
                TagTone.Success,
                DsR.drawable.sb_ic_check_circle
            )

            is CountResult.Flagged -> Triple(stringResource(R.string.stock_result_flagged), TagTone.Warning, DsR.drawable.sb_ic_schedule)

            CountResult.Saved -> Triple(stringResource(R.string.stock_result_saved), TagTone.Info, DsR.drawable.sb_ic_cloud_off)

            CountResult.Refused -> Triple(stringResource(R.string.stock_result_refused), TagTone.Error, DsR.drawable.sb_ic_error)
        }
    // Said once by TalkBack when it appears; a word, an icon and a colour, never colour alone.
    StatusTag(text, tone, icon, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
}

@Composable
private fun Recent(ui: CheckUi) {
    val spacing = StockbridgeTheme.spacing
    Text(stringResource(R.string.stock_recent), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
    ui.recent.forEach { c ->
        Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            Text(
                stringResource(R.string.stock_recent_line, ui.nameOf(c.lotId) ?: c.lotId.take(SHORT_ID), c.countedQty, c.systemQty),
                style = MaterialTheme.typography.bodyLarge
            )
            if (c.status == StockCountStatus.APPLIED) {
                StatusTag(stringResource(R.string.stock_status_applied), TagTone.Success, DsR.drawable.sb_ic_check_circle)
            } else {
                StatusTag(stringResource(R.string.stock_status_flagged), TagTone.Warning, DsR.drawable.sb_ic_schedule)
            }
            HorizontalDivider(color = StockbridgeTheme.colors.rule)
        }
    }
}

private const val HELPER = "HELPER"
private const val SHORT_ID = 8
