package com.teamterra.stockbridge.feature.route.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import com.teamterra.stockbridge.core.designsystem.R as DsR
import com.teamterra.stockbridge.core.designsystem.component.ButtonKind
import com.teamterra.stockbridge.core.designsystem.component.LotCode
import com.teamterra.stockbridge.core.designsystem.component.PaperChit
import com.teamterra.stockbridge.core.designsystem.component.RubberStamp
import com.teamterra.stockbridge.core.designsystem.component.StampTone
import com.teamterra.stockbridge.core.designsystem.component.StatusTag
import com.teamterra.stockbridge.core.designsystem.component.StepperShapes
import com.teamterra.stockbridge.core.designsystem.component.StockbridgeButton
import com.teamterra.stockbridge.core.designsystem.component.TagTone
import com.teamterra.stockbridge.core.designsystem.component.paperFieldColors
import com.teamterra.stockbridge.core.designsystem.component.paperStepperColors
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.designsystem.theme.tabularFigures
import com.teamterra.stockbridge.feature.route.R
import com.teamterra.stockbridge.feature.route.data.HandOver
import com.teamterra.stockbridge.feature.route.data.Visit
import com.teamterra.stockbridge.feature.route.data.VisitItem

/** One line to count: the planned number, a stepper that cannot go above it, and the batch to check on the pack. */
@Composable
fun CountLine(item: VisitItem, n: Int, onCount: (Int) -> Unit, enabled: Boolean, splitLabel: String? = null) {
    val spacing = StockbridgeTheme.spacing
    val displayName = formatUnits(item.name)
    val said = stringResource(R.string.rt_count_a11y, n, item.qty, displayName)
    Column(verticalArrangement = Arrangement.spacedBy(spacing.s)) {
        Text(displayName, style = MaterialTheme.typography.titleMedium)
        splitLabel?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = StockbridgeTheme.colors.inkSoft)
        }
        item.batchCode?.let { LotCode(stringResource(R.string.rt_batch, it)) }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            OutlinedIconButton(shapes = StepperShapes, colors = paperStepperColors(), onClick = {
                onCount(n - 1)
            }, enabled = enabled && n > 0, modifier = Modifier.size(spacing.xxxl + spacing.l)) {
                Icon(painterResource(DsR.drawable.sb_ic_remove), contentDescription = stringResource(R.string.rt_count_less))
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    n.toString(),
                    style = MaterialTheme.typography.displayMedium.tabularFigures(),
                    textAlign = TextAlign.Center,
                    modifier =
                        Modifier.semantics {
                            contentDescription = said
                            liveRegion = LiveRegionMode.Polite
                        }
                )
                Text(
                    stringResource(R.string.rt_count_of, item.qty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (n < item.qty) StockbridgeTheme.colors.munim else StockbridgeTheme.colors.inkSoft
                )
            }
            OutlinedIconButton(shapes = StepperShapes, colors = paperStepperColors(), onClick = {
                onCount(n + 1)
            }, enabled = enabled && n < item.qty, modifier = Modifier.size(spacing.xxxl + spacing.l)) {
                Icon(painterResource(DsR.drawable.sb_ic_add), contentDescription = stringResource(R.string.rt_count_more))
            }
        }
    }
}

/** A tick row, 48 dp tall, the whole row is the target. */
@Composable
fun TickRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true, note: String? = null) {
    val spacing = StockbridgeTheme.spacing
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = spacing.touchTarget)
            .toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.m)
    ) {
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
        Column(Modifier.weight(1f)) {
            Text(text, style = MaterialTheme.typography.bodyLarge)
            note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = StockbridgeTheme.colors.inkSoft) }
        }
    }
}

/** The count form at an open stop: each line, the batch tick, the papers handed over. */
@Composable
fun CountForm(visit: Visit, ui: HandOverUi, enabled: Boolean, vm: HandOverActions) {
    val spacing = StockbridgeTheme.spacing
    val isPickUp = visit.action == com.teamterra.stockbridge.feature.route.data.StopAction.PickUp
    Text(
        stringResource(if (isPickUp) R.string.rt_count_pickup_title else R.string.rt_count_title),
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.semantics { heading() }
    )
    Text(stringResource(R.string.rt_count_body), style = MaterialTheme.typography.bodyMedium, color = StockbridgeTheme.colors.inkSoft)
    val byName = visit.items.groupBy { formatUnits(it.name) }
    val splitIndex = mutableMapOf<String, Int>()
    PaperChit {
        visit.items.forEachIndexed { i, item ->
            if (i > 0) HorizontalDivider(color = StockbridgeTheme.colors.rule, modifier = Modifier.padding(vertical = spacing.m))
            val key = formatUnits(item.name)
            val group = byName.getValue(key)
            val splitLabel =
                if (group.size > 1) {
                    val idx = (splitIndex[key] ?: 0) + 1
                    splitIndex[key] = idx
                    stringResource(R.string.rt_count_split, idx, group.size, item.qty)
                } else {
                    null
                }
            CountLine(item, ui.count(item.moveId, item.qty), { vm.setCount(item.moveId, it, item.qty) }, enabled, splitLabel)
        }
    }
    TickRow(stringResource(R.string.rt_batch_check), ui.batchChecked, vm::checkBatch, enabled, stringResource(R.string.rt_batch_check_note))
    if (visit.papers.isNotEmpty()) {
        Text(
            stringResource(R.string.rt_papers_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics {
                heading()
            }
        )
        visit.papers.forEach { p ->
            TickRow(paperText(p), p.id in ui.papers, { vm.tickPaper(p.id, it) }, enabled, stringResource(R.string.rt_paper_owner_sees))
        }
    }
}

/** What the screen can ask of the hand-over (the view model, or a stub in previews). */
interface HandOverActions {
    fun setCount(moveId: String, n: Int, planned: Int)

    fun checkBatch(checked: Boolean)

    fun tickPaper(id: String, on: Boolean)

    fun typeCode(raw: String)
}

/** The count is in: ask the owner. Their tap ends it; or they read out the code and the driver types it. */
@Composable
fun WaitingForOwner(visit: Visit, ui: HandOverUi, enabled: Boolean, vm: HandOverActions) {
    RubberStamp(stringResource(R.string.rt_stamp_waiting), StampTone.Waiting)
    Text(
        stringResource(R.string.rt_waiting_title, visit.countedUnits ?: visit.units),
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.semantics { heading() }
    )
    Text(stringResource(R.string.rt_waiting_body, visit.shopName), style = MaterialTheme.typography.bodyLarge)
    OutlinedTextField(
        colors = paperFieldColors(),
        value = ui.code,
        onValueChange = vm::typeCode,
        label = { Text(stringResource(R.string.rt_code_label)) },
        singleLine = true,
        enabled = enabled,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        textStyle = MaterialTheme.typography.headlineMedium.tabularFigures(),
        modifier = Modifier.fillMaxWidth()
    )
}

/** The count is saved on this phone and sends by itself when the phone is back online; then the owner is asked. */
@Composable
fun QueuedCount(visit: Visit) {
    RubberStamp(stringResource(R.string.rt_stamp_saved), StampTone.Waiting)
    Text(
        stringResource(R.string.rt_queued_title),
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.semantics { heading() }
    )
    Text(stringResource(R.string.rt_queued_body), style = MaterialTheme.typography.bodyLarge)
}

/** A stop that is over: confirmed (stamped), or failed with what happens next. */
@Composable
fun StopOutcome(visit: Visit, land: Boolean) {
    if (visit.heldBy != null) {
        RubberStamp(stringResource(R.string.rt_stamp_not_done), StampTone.Refused, land = land)
        Text(stringResource(R.string.rt_held_title, visit.heldBy), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.rt_failed_next), style = MaterialTheme.typography.bodyLarge, color = StockbridgeTheme.colors.inkSoft)
    } else if (visit.failReason != null) {
        RubberStamp(stringResource(R.string.rt_stamp_not_done), StampTone.Refused, land = land)
        Text(stringResource(failWords(visit.failReason)), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.rt_failed_next), style = MaterialTheme.typography.bodyLarge, color = StockbridgeTheme.colors.inkSoft)
    } else {
        RubberStamp(stringResource(R.string.rt_stamp_done), StampTone.Yes, land = land)
        Text(
            stringResource(R.string.rt_done_body, visit.countedUnits ?: visit.units),
            style = MaterialTheme.typography.titleMedium
        )
    }
}

fun failWords(reason: String?): Int = when (reason) {
    "shop_closed" -> R.string.rt_fail_closed
    "owner_absent" -> R.string.rt_fail_away
    "owner_refused" -> R.string.rt_fail_refused
    else -> R.string.rt_fail_other
}

/** The last action's answer, in words, with an icon: never colour alone. */
@Composable
fun HandOverResult(r: HandOver) {
    val (text, tone, icon) =
        when (r) {
            HandOver.Sent -> Triple(stringResource(R.string.rt_result_sent), TagTone.Success, DsR.drawable.sb_ic_check_circle)

            HandOver.Saved -> Triple(stringResource(R.string.rt_result_saved), TagTone.Info, DsR.drawable.sb_ic_cloud_off)

            HandOver.Offline -> Triple(stringResource(R.string.rt_result_offline), TagTone.Warning, DsR.drawable.sb_ic_cloud_off)

            HandOver.Stale -> Triple(stringResource(R.string.rt_result_stale), TagTone.Warning, DsR.drawable.sb_ic_sync)

            is HandOver.Failed ->
                Triple(
                    stringResource(if (r.awaitingOwners) R.string.rt_result_failed_asked else R.string.rt_result_failed),
                    TagTone.Info,
                    DsR.drawable.sb_ic_info
                )

            is HandOver.Refused ->
                Triple(
                    stringResource(
                        when (r.code) {
                            "wrong_code" -> R.string.rt_result_wrong_code
                            "too_many_codes" -> R.string.rt_result_too_many
                            "code_expired" -> R.string.rt_result_code_expired
                            "not_waiting", "stop_closed" -> R.string.rt_result_closed
                            else -> R.string.rt_result_refused
                        }
                    ),
                    TagTone.Error,
                    DsR.drawable.sb_ic_error
                )
        }
    StatusTag(text, tone, icon, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
}

/** "Problem at this shop": the three exceptions, each saying what happens next. */
@Composable
fun ProblemDialog(onPick: (FailReason) -> Unit, onDismiss: () -> Unit) {
    val spacing = StockbridgeTheme.spacing
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rt_problem_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.s)) {
                Text(stringResource(R.string.rt_problem_body), style = MaterialTheme.typography.bodyMedium)
                FailReason.entries.forEach { r ->
                    StockbridgeButton(
                        stringResource(failWords(r.wire)),
                        { onPick(r) },
                        Modifier.fillMaxWidth(),
                        kind = ButtonKind.Outlined
                    )
                }
                Text(
                    stringResource(R.string.rt_problem_count_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = StockbridgeTheme.colors.inkSoft
                )
            }
        },
        confirmButton = {},
        dismissButton = { StockbridgeButton(stringResource(R.string.rt_cancel), onDismiss, kind = ButtonKind.Text) }
    )
}
