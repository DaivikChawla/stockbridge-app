package com.teamterra.stockbridge.feature.bills

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.teamterra.stockbridge.core.designsystem.R as DsR
import com.teamterra.stockbridge.core.designsystem.component.AmountText
import com.teamterra.stockbridge.core.designsystem.component.ButtonKind
import com.teamterra.stockbridge.core.designsystem.component.EmptyState
import com.teamterra.stockbridge.core.designsystem.component.ErrorState
import com.teamterra.stockbridge.core.designsystem.component.LedgerMargin
import com.teamterra.stockbridge.core.designsystem.component.LoadingState
import com.teamterra.stockbridge.core.designsystem.component.PaperChit
import com.teamterra.stockbridge.core.designsystem.component.RedHand
import com.teamterra.stockbridge.core.designsystem.component.SimulatedTag
import com.teamterra.stockbridge.core.designsystem.component.StatusTag
import com.teamterra.stockbridge.core.designsystem.component.StockbridgeButton
import com.teamterra.stockbridge.core.designsystem.component.TagTone
import com.teamterra.stockbridge.core.designsystem.component.formatRupees
import com.teamterra.stockbridge.core.designsystem.component.ledgerPaper
import com.teamterra.stockbridge.core.designsystem.component.paperSegmentColors
import com.teamterra.stockbridge.core.designsystem.component.tabContent
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeShapeTokens
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.designsystem.theme.tabularFigures
import com.teamterra.stockbridge.core.model.api.SaleOut
import com.teamterra.stockbridge.core.ui.SbTopBar
import com.teamterra.stockbridge.feature.counter.data.BasketLine
import com.teamterra.stockbridge.feature.counter.data.Question
import com.teamterra.stockbridge.feature.counter.data.baskets
import com.teamterra.stockbridge.feature.counter.data.parseQuestion
import com.teamterra.stockbridge.feature.counter.ui.BasketChit
import com.teamterra.stockbridge.feature.counter.ui.ChitState
import com.teamterra.stockbridge.feature.counter.ui.ItemPickerSheet
import com.teamterra.stockbridge.feature.counter.ui.ListenButton
import com.teamterra.stockbridge.feature.counter.ui.OneTapOption
import com.teamterra.stockbridge.feature.counter.ui.OneTapQuestion
import com.teamterra.stockbridge.feature.counter.ui.QtyLine
import com.teamterra.stockbridge.feature.counter.ui.ShopZone
import com.teamterra.stockbridge.feature.counter.ui.UndoLine
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter

// ---------------------------------------------------------------- the list

/** Bills (task 21, board 05 in v2 paper): Today / Yesterday / This week, each day with its total, state in words. */
@Composable
fun BillsRoute(openBill: (String) -> Unit, vm: BillsViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    BillsContent(ui, vm::setRange, vm::refresh, openBill, vm::dismiss)
}

@Composable
fun BillsContent(
    ui: BillsUi,
    onRange: (BillRange) -> Unit,
    onRetry: () -> Unit,
    openBill: (String) -> Unit,
    onDismiss: (RefusedBill) -> Unit = {}
) {
    val spacing = StockbridgeTheme.spacing
    Column(
        Modifier
            .fillMaxSize()
            .ledgerPaper()
            .statusBarsPadding()
            .padding(top = spacing.m)
    ) {
        // The heading and the range stay; the bills scroll on a sheet of their own, so its lines move with them.
        val side = Modifier.padding(start = LedgerMargin.contentStart, end = spacing.gutter)
        Text(
            stringResource(R.string.bills_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            modifier = side.semantics { heading() }
        )
        Spacer(Modifier.size(spacing.s))
        Box(side) { RangeSwitch(ui.range, onRange) }
        Spacer(Modifier.size(spacing.s))
        when {
            ui.load == Load.Loading && ui.summary.days.isEmpty() -> Box(side) { LoadingState() }

            // Bills waiting on this phone still show when the server can't be read (the offline demo).
            ui.load == Load.Failed && ui.summary.days.isEmpty() -> Box(side) {
                ErrorState(stringResource(R.string.bills_error_title), stringResource(R.string.bills_error_body), onRetry = onRetry)
            }

            ui.summary.days.isEmpty() -> Box(side) {
                EmptyState(
                    stringResource(R.string.bills_empty_title),
                    stringResource(R.string.bills_empty_body),
                    icon = DsR.drawable.sb_ic_receipt_long
                )
            }

            else -> {
                if (ui.load == Load.Failed) {
                    Row(side, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.bills_error_title),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        StockbridgeButton(stringResource(R.string.bills_retry), onRetry, kind = ButtonKind.Text)
                    }
                }
                BillList(ui, openBill, onDismiss)
            }
        }
    }
}

@Composable
private fun RangeSwitch(range: BillRange, onRange: (BillRange) -> Unit) {
    val options = listOf(
        BillRange.Today to R.string.bills_today,
        BillRange.Yesterday to R.string.bills_yesterday,
        BillRange.Week to R.string.bills_week
    )
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().testTag("range")) {
        options.forEachIndexed { i, (r, text) ->
            SegmentedButton(
                colors = paperSegmentColors(),
                selected = range == r,
                onClick = { onRange(r) },
                shape = SegmentedButtonDefaults.itemShape(i, options.size)
            ) { Text(stringResource(text), maxLines = 1) }
        }
    }
}

@Composable
private fun BillList(ui: BillsUi, openBill: (String) -> Unit, onDismiss: (RefusedBill) -> Unit) {
    val spacing = StockbridgeTheme.spacing
    val list = rememberLazyListState()
    LazyColumn(
        state = list,
        contentPadding = PaddingValues(start = LedgerMargin.contentStart, end = spacing.gutter),
        verticalArrangement = Arrangement.spacedBy(spacing.xs),
        modifier = Modifier.fillMaxSize().ledgerPaper(list).tabContent().testTag("bill-list")
    ) {
        item {
            Text(
                pluralStringResource(R.plurals.bills_summary, ui.summary.count, ui.summary.count, formatRupees(ui.summary.settledPaise)),
                style = MaterialTheme.typography.titleMedium.tabularFigures(),
                modifier = Modifier.testTag("bills-summary")
            )
            if (ui.summary.needYou > 0) {
                Text(
                    stringResource(R.string.bills_need_you, ui.summary.needYou),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
        ui.summary.days.forEach { day ->
            if (ui.range == BillRange.Week) {
                item(key = "day-${day.day}") {
                    Row(Modifier.fillMaxWidth().padding(top = spacing.m), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            dayName(day.day, ui.today),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f).semantics { heading() }
                        )
                        Text(formatRupees(day.settledPaise), style = MaterialTheme.typography.titleSmall.tabularFigures())
                    }
                    HorizontalDivider(thickness = LedgerMargin.hairline, color = StockbridgeTheme.colors.ink)
                }
            }
            items(day.rows, key = { it.id }) { row ->
                Column(Modifier.animateItem()) {
                    BillRowItem(ui, row, onClick = row.sale?.let { { openBill(it.id) } })
                    row.refused?.let { NotSaved(it, onDismiss) }
                }
            }
        }
        item { Spacer(Modifier.size(spacing.xxl)) }
    }
}

@Composable
private fun BillRowItem(ui: BillsUi, row: BillRow, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    val spacing = StockbridgeTheme.spacing
    Surface(
        color = StockbridgeTheme.colors.card,
        contentColor = StockbridgeTheme.colors.ink,
        shape = StockbridgeShapeTokens.chip,
        border = BorderStroke(LedgerMargin.hairline, StockbridgeTheme.colors.rule),
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = spacing.xxs)
            .testTag("bill-${row.id}")
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = spacing.touchTarget)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = spacing.m, vertical = spacing.s),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                Text(
                    row.itemIds.joinToString(", ") { (id, n) -> if (n > 1) "$n ${ui.label(id)}" else ui.label(id) }
                        .ifEmpty {
                            stringResource(if (row.refused != null) R.string.bills_items_not_kept else R.string.bills_no_items)
                        },
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                // No chip per row (ADR-042): a demo payment reads "Simulated UPI" here, and the bill detail keeps its tag.
                Text(
                    stringResource(R.string.bills_time_source, clock(row.at), sourceName(row.source, row.simulated)),
                    style = MaterialTheme.typography.bodySmall,
                    color = StockbridgeTheme.colors.inkSoft
                )
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                row.amountPaise?.let {
                    Text(
                        formatRupees(it),
                        style = MaterialTheme.typography.titleMedium.tabularFigures(),
                        fontWeight = FontWeight.Bold
                    )
                }
                StatusTagFor(row.status)
            }
        }
    }
}

/** Under a bill the server refused: why, what to do, and Done once the owner has read it. */
@Composable
private fun NotSaved(refused: RefusedBill, onDismiss: (RefusedBill) -> Unit) {
    Column(Modifier.testTag("not-saved-${refused.outboxId}")) {
        Text(
            stringResource(if (refused.paymentUsed) R.string.bills_refused_payment else R.string.bills_refused_other),
            style = MaterialTheme.typography.bodyMedium
        )
        StockbridgeButton(stringResource(R.string.bills_refused_done), { onDismiss(refused) }, kind = ButtonKind.Text)
    }
}

@Composable
fun StatusTagFor(status: BillStatus, modifier: Modifier = Modifier) {
    val (text, tone, icon) =
        when (status) {
            BillStatus.Saved -> Triple(R.string.bills_st_saved, TagTone.Success, DsR.drawable.sb_ic_check_circle)
            BillStatus.NeedsAnswer -> Triple(R.string.bills_st_needs, TagTone.Warning, DsR.drawable.sb_ic_info)
            BillStatus.Check -> Triple(R.string.bills_st_check, TagTone.Error, DsR.drawable.sb_ic_warning)
            BillStatus.Cash -> Triple(R.string.bills_st_cash, TagTone.Neutral, DsR.drawable.sb_ic_check_circle)
            BillStatus.Waiting -> Triple(R.string.bills_st_waiting, TagTone.Info, DsR.drawable.sb_ic_schedule)
            BillStatus.CouldNotSend -> Triple(R.string.bills_st_failed, TagTone.Error, DsR.drawable.sb_ic_cloud_off)
        }
    StatusTag(stringResource(text), tone, icon, modifier)
}

// ---------------------------------------------------------------- one bill

@Composable
fun BillDetailRoute(onBack: () -> Unit, vm: BillDetailViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    BillDetailContent(ui, vm, onBack)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BillDetailContent(ui: BillDetailUi, vm: BillDetailViewModel?, onBack: () -> Unit) {
    val spacing = StockbridgeTheme.spacing
    val sale = ui.sale
    val title = sale?.let { s -> parseInstant(s.clientCreatedAt)?.let { stringResource(R.string.bills_detail_title, clock(it)) } }
    // Predictive back while changing the bill leaves the editor, not the bill.
    BackHandler(enabled = ui.editing != null) { vm?.cancelEdit() }
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize().ledgerPaper(scroll)) {
        SbTopBar(
            title ?: stringResource(R.string.bills_title),
            onBack = if (ui.editing !=
                null
            ) {
                vm?.let { it::cancelEdit } ?: onBack
            } else {
                onBack
            }
        )
        when {
            sale == null && ui.load == Load.Failed -> ErrorState(
                stringResource(
                    R.string.bills_error_title
                ),
                stringResource(R.string.bills_error_body),
                onRetry = {
                    vm?.reload()
                }
            )

            sale == null -> LoadingState()

            else -> Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(scroll)
                    .padding(start = LedgerMargin.contentStart, end = spacing.gutter, bottom = spacing.xxl),
                verticalArrangement = Arrangement.spacedBy(spacing.m)
            ) {
                if (ui.editing != null) Editor(ui, vm) else Detail(ui, sale, vm)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Detail(ui: BillDetailUi, sale: SaleOut, vm: BillDetailViewModel?) {
    val spacing = StockbridgeTheme.spacing
    val status = statusOf(sale)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            AmountText((sale.paidPaise ?: sale.totalPaise).toLong())
        }
        StatusTagFor(status)
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.s)) {
        Text(paidBy(sale), style = MaterialTheme.typography.bodyLarge)
        if (sale.paymentSource == "simulated_upi") SimulatedTag()
    }
    Text(capturedBy(sale), style = MaterialTheme.typography.bodyMedium, color = StockbridgeTheme.colors.inkSoft)
    if (sale.checksumResult == "match" && sale.status == "saved") {
        StatusTag(stringResource(R.string.bills_matched), TagTone.Success, DsR.drawable.sb_ic_check_circle)
    }
    if (status == BillStatus.Check) {
        RedHand(
            stringResource(R.string.bills_check_note, formatRupees(sale.totalPaise.toLong()), formatRupees((sale.paidPaise ?: 0).toLong()))
        )
    }
    // A bill waiting for the owner: the shared one-tap question, or yes / no on the bill that adds up.
    val question = sale.question?.let(::parseQuestion)
    if (question?.kind == Question.Kind.Confirm) {
        RedHand(stringResource(R.string.bills_ask_confirm, formatRupees((sale.paidPaise ?: 0).toLong())))
        val bill = question.bill.map { BasketLine(it.itemId, it.qty, it.pricePaise, differs = false) }
        BasketChit(stringResource(R.string.bills_items), bill, ui::label, ChitState.Open, null)
        if (ui.chosen == null) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.s)) {
                StockbridgeButton(stringResource(R.string.bills_confirm_yes), {
                    vm?.confirm(true)
                }, confirms = true, modifier = Modifier.testTag("confirm-yes"))
                StockbridgeButton(stringResource(R.string.bills_confirm_no), { vm?.confirm(false) }, kind = ButtonKind.Outlined)
            }
        } else {
            UndoLine(seconds = UNDO_SECONDS, onUndo = { vm?.undoAnswer() }, key = ui.chosen)
        }
    }
    question?.takeIf { it.kind == Question.Kind.Split }?.let { q -> baskets(q) { null } }?.let { drawn ->
        // Two customers bought same-price items: tap the basket that was this customer's (p69).
        RedHand(stringResource(R.string.bills_ask_split, drawn.size, formatRupees((sale.paidPaise ?: 0).toLong())))
        drawn.forEachIndexed { k, b ->
            BasketChit(
                stringResource(R.string.bills_basket, ('A' + k).toString()),
                b.lines,
                ui::label,
                when (ui.chosen) {
                    null -> ChitState.Open
                    b.answerItemId -> ChitState.Chosen
                    else -> ChitState.SetAside
                },
                onClick = { if (ui.chosen == null) vm?.answer(null, requireNotNull(b.answerItemId)) },
                modifier = Modifier.testTag("split-$k")
            )
        }
        if (ui.chosen != null) UndoLine(seconds = UNDO_SECONDS, onUndo = { vm?.undoAnswer() }, key = ui.chosen)
    }
    question?.takeIf { it.kind == Question.Kind.Pack && it.options.isNotEmpty() }?.let { q ->
        OneTapQuestion(
            question = q.heard?.let { stringResource(R.string.bills_ask_pack, it) } ?: stringResource(R.string.bills_ask_pack_unknown),
            options = q.options.map { OneTapOption(it.itemId, ui.label(it.itemId), it.pricePaise) },
            chosen = ui.chosen,
            onPick = { vm?.answer(q.line, it) },
            onUndo = { vm?.undoAnswer() }
        )
    }
    val lines = sale.lines.map { BasketLine(it.itemId, it.qty, it.unitPricePaise.toLong(), differs = false) }
    if (lines.isNotEmpty()) {
        BasketChit(
            stringResource(R.string.bills_items),
            lines,
            ui::label,
            if (status == BillStatus.Saved) ChitState.Paid else ChitState.Open,
            null,
            totalPaise = sale.totalPaise.toLong()
        )
    }
    sale.lines.mapNotNull { it.heard }.takeIf { it.isNotEmpty() }?.let { heard ->
        Text(stringResource(R.string.bills_heard_as, heard.joinToString(", ")), style = MaterialTheme.typography.bodyMedium)
    }
    ui.problem?.let { ProblemTag(it, sale) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.s), verticalArrangement = Arrangement.spacedBy(spacing.s)) {
        ListenButton(spoken(ui, sale))
        if (ui.canEdit()) {
            StockbridgeButton(stringResource(R.string.bills_edit), {
                vm?.startEdit()
            }, kind = ButtonKind.Tonal, modifier = Modifier.testTag("change-bill"))
        }
    }
    sale.editableUntil?.let(::parseInstant)?.takeIf { ui.canEdit() }?.let {
        Text(
            stringResource(R.string.bills_edit_until, clock(it)),
            style = MaterialTheme.typography.bodySmall,
            color = StockbridgeTheme.colors.inkSoft
        )
    }
    val edits = sale.edits.orEmpty()
    if (edits.isNotEmpty()) {
        Text(
            stringResource(R.string.bills_history),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics {
                heading()
            }
        )
        edits.forEach { e ->
            val at = parseInstant(e.at)?.let(::clock).orEmpty()
            Text(
                stringResource(
                    if (e.editorRole == "helper") R.string.bills_history_helper else R.string.bills_history_owner,
                    at,
                    formatRupees(e.beforeTotalPaise.toLong()),
                    formatRupees(e.afterTotalPaise.toLong())
                ),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag("edit-history")
            )
        }
    }
}

/** Changing the bill: the lines with steppers, add an item, and Save with the version the owner saw. */
@Composable
private fun Editor(ui: BillDetailUi, vm: BillDetailViewModel?) {
    val spacing = StockbridgeTheme.spacing
    val sale = ui.sale ?: return
    val draft = ui.editing ?: return
    var picker by rememberSaveable { mutableStateOf(false) }
    val cash = sale.paymentSource == "cash"
    val total = draft.totalPaise(ui::priceOf)
    PaperChit(Modifier.testTag("bill-editor")) {
        Text(stringResource(R.string.bills_editing), style = MaterialTheme.typography.titleMedium)
        draft.lines.forEach { line ->
            QtyLine(ui.label(line.itemId), line.qty, ui.priceOf(line.itemId), line.itemId, onQty = { q ->
                vm?.editDraft { it.setQty(line.itemId, q) }
            })
        }
        StockbridgeButton(stringResource(R.string.bills_add_item), { picker = true }, kind = ButtonKind.Text)
        total?.let {
            Row {
                Text(stringResource(R.string.bills_new_total), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(formatRupees(it), style = MaterialTheme.typography.titleLarge.tabularFigures(), fontWeight = FontWeight.ExtraBold)
            }
        }
        val paid = sale.paidPaise?.toLong()
        if (!cash && total != null && paid != null && total != paid) {
            RedHand(stringResource(R.string.bills_check_note, formatRupees(total), formatRupees(paid)))
        }
        ui.problem?.let { ProblemTag(it, sale) }
        StockbridgeButton(
            if (cash &&
                total != null
            ) {
                stringResource(R.string.bills_save_cash, formatRupees(total))
            } else {
                stringResource(R.string.bills_save)
            },
            { vm?.saveEdit() },
            // A cash bill is confirmed at the total shown: no total, no Save.
            enabled = draft.lines.isNotEmpty() && !ui.saving && (!cash || total != null),
            confirms = true,
            modifier = Modifier.fillMaxWidth().testTag("save-edit")
        )
        StockbridgeButton(stringResource(R.string.bills_cancel), { vm?.cancelEdit() }, kind = ButtonKind.Text)
    }
    if (picker) {
        ItemPickerSheet(ui.catalogue, draft::qtyOf, onPick = { id -> vm?.editDraft { it.add(id) } }, onDismiss = { picker = false })
    }
}

@Composable
private fun ProblemTag(p: EditProblem, sale: SaleOut) {
    val text =
        when (p) {
            EditProblem.Changed -> stringResource(R.string.bills_problem_changed)
            EditProblem.WindowClosed -> stringResource(R.string.bills_problem_window)
            EditProblem.DoesNotAddUp -> stringResource(R.string.bills_problem_adds, formatRupees((sale.paidPaise ?: 0).toLong()))
            EditProblem.OnKhata -> stringResource(R.string.bills_problem_khata)
            EditProblem.StockCounted -> stringResource(R.string.bills_problem_counted)
            EditProblem.NotEditable -> stringResource(R.string.bills_problem_not_editable)
            EditProblem.Offline -> stringResource(R.string.bills_problem_offline)
            EditProblem.Failed -> stringResource(R.string.bills_problem_failed)
        }
    StatusTag(text, TagTone.Error, DsR.drawable.sb_ic_error, Modifier.testTag("edit-problem"))
}

@Composable
private fun paidBy(sale: SaleOut): String {
    val at = parseInstant(sale.clientCreatedAt)?.let(::clock).orEmpty()
    return when (sale.paymentSource) {
        "cash" -> if (sale.onKhata) stringResource(R.string.bills_on_khata, at) else stringResource(R.string.bills_paid_cash, at)

        else -> sale.upiApp?.let { stringResource(R.string.bills_paid_by_app, appLabel(it), at) }
            ?: stringResource(R.string.bills_paid_by, at)
    }
}

@Composable
private fun capturedBy(sale: SaleOut): String = stringResource(
    when {
        sale.capturedBy == "helper" -> R.string.bills_by_helper
        sale.mode == "auto" -> R.string.bills_by_auto
        else -> R.string.bills_by_manual
    }
)

@Composable
private fun spoken(ui: BillDetailUi, sale: SaleOut): String {
    val items = sale.lines.joinToString(", ") { "${it.qty} ${ui.catalogue[it.itemId]?.name ?: it.itemId}" }
    return stringResource(R.string.bills_spoken, items, formatRupees(sale.totalPaise.toLong()))
}

@Composable
private fun sourceName(source: String, simulated: Boolean): String = stringResource(
    when {
        source == "cash" -> R.string.bills_src_cash
        simulated -> R.string.bills_src_upi_simulated
        else -> R.string.bills_src_upi
    }
)

@Composable
private fun appLabel(app: String): String = stringResource(
    when (app) {
        "phonepe" -> R.string.bills_app_phonepe
        "gpay" -> R.string.bills_app_gpay
        "paytm" -> R.string.bills_app_paytm
        "bhim" -> R.string.bills_app_bhim
        else -> R.string.bills_app_simulated
    }
)

@Composable
private fun dayName(day: LocalDate, today: LocalDate): String = when (day) {
    today -> stringResource(R.string.bills_today)
    today.minusDays(1) -> stringResource(R.string.bills_yesterday)
    else -> dayFormat.format(day)
}

private val clockFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a")
private val dayFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM")

private const val UNDO_SECONDS = 5

internal fun clock(at: Instant): String = clockFormat.format(at.atZone(ShopZone)).lowercase()
