package com.teamterra.stockbridge.feature.books.reorder

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import com.teamterra.stockbridge.core.designsystem.component.RubberStamp
import com.teamterra.stockbridge.core.designsystem.component.StampTone
import com.teamterra.stockbridge.core.designsystem.component.StatusTag
import com.teamterra.stockbridge.core.designsystem.component.StockbridgeButton
import com.teamterra.stockbridge.core.designsystem.component.TagTone
import com.teamterra.stockbridge.core.designsystem.component.formatRupees
import com.teamterra.stockbridge.core.designsystem.component.ledgerPaper
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.designsystem.theme.tabularFigures
import com.teamterra.stockbridge.core.ui.SbTopBar
import com.teamterra.stockbridge.feature.books.R
import com.teamterra.stockbridge.feature.books.Stepper
import com.teamterra.stockbridge.feature.books.dayLabel
import com.teamterra.stockbridge.feature.counter.ui.packPhoto

interface ReorderActions {
    fun retry()

    fun change(itemId: String, delta: Int)

    fun send()

    fun askAnyway()

    fun confirmAnyway()

    fun dismissAnyway()
}

@Composable
fun ReorderRoute(onBack: () -> Unit) {
    val vm: ReorderViewModel = hiltViewModel()
    val ui by vm.ui.collectAsStateWithLifecycle()
    val actions =
        remember(vm) {
            object : ReorderActions {
                override fun retry() = vm.load()

                override fun change(itemId: String, delta: Int) = vm.change(itemId, delta)

                override fun send() = vm.send()

                override fun askAnyway() = vm.askAnyway()

                override fun confirmAnyway() = vm.confirmAnyway()

                override fun dismissAnyway() = vm.dismissAnyway()
            }
        }
    ReorderScreen(ui, actions, onBack)
}

@Composable
fun ReorderScreen(ui: ReorderUi, actions: ReorderActions, onBack: () -> Unit) {
    val spacing = StockbridgeTheme.spacing
    val title =
        ui.vanDay?.let { stringResource(R.string.books_reorder_title, dayLabel(it)) } ?: stringResource(R.string.books_reorder_title_plain)
    Scaffold(topBar = { SbTopBar(title, onBack = onBack) }) { padding ->
        val list = rememberLazyListState()
        Column(Modifier.padding(padding).fillMaxSize().ledgerPaper(list)) {
            val statePad = Modifier.padding(start = LedgerMargin.contentStart, end = spacing.gutter, top = spacing.l, bottom = spacing.l)
            val order = ui.order
            when {
                ui.load == ReorderLoad.OwnerOnly ->
                    EmptyState(
                        stringResource(R.string.books_reorder_title_plain),
                        stringResource(R.string.books_reorder_owner_only),
                        statePad
                    )

                ui.load == ReorderLoad.Loading -> LoadingState(statePad)

                ui.load == ReorderLoad.Failed || order == null ->
                    ErrorState(
                        stringResource(R.string.books_couldnt_load),
                        stringResource(R.string.books_couldnt_load_body),
                        statePad,
                        onRetry = actions::retry
                    )

                ui.sent != null -> Sent(ui)

                order.items.isEmpty() ->
                    EmptyState(
                        stringResource(R.string.books_reorder_empty_title),
                        stringResource(R.string.books_reorder_empty_body),
                        statePad
                    )

                else -> OrderPage(ui, order, actions, list)
            }
        }
    }
    ui.confirmOver?.let { over ->
        val total = ui.order?.totalPaise ?: 0
        val left = ui.order?.budgetLeftPaise ?: 0
        AlertDialog(
            onDismissRequest = actions::dismissAnyway,
            title = { Text(stringResource(R.string.books_reorder_confirm_title, formatRupees(over))) },
            text = { Text(stringResource(R.string.books_reorder_confirm_body, formatRupees(total), formatRupees(left))) },
            confirmButton = {
                StockbridgeButton(
                    stringResource(R.string.books_reorder_confirm_yes, formatRupees(total)),
                    actions::confirmAnyway,
                    confirms = true
                )
            },
            dismissButton = { StockbridgeButton(stringResource(R.string.books_cancel), actions::dismissAnyway, kind = ButtonKind.Text) }
        )
    }
}

@Composable
private fun OrderPage(ui: ReorderUi, order: Order, actions: ReorderActions, list: LazyListState) {
    val spacing = StockbridgeTheme.spacing
    LazyColumn(
        state = list,
        contentPadding = PaddingValues(start = LedgerMargin.contentStart, end = spacing.gutter, top = spacing.l, bottom = spacing.xxl),
        verticalArrangement = Arrangement.spacedBy(spacing.m)
    ) {
        item { BudgetCard(ui, order) }
        items(order.items, key = { it.itemId }) { ItemRow(it, order.qtyOf(it.itemId), actions, enabled = !ui.sending) }
        item { Footer(ui, order, actions) }
    }
}

@Composable
private fun BudgetCard(ui: ReorderUi, order: Order) {
    val spacing = StockbridgeTheme.spacing
    val budget = (ui.shop?.weeklyBudgetPaise ?: 0).toLong()
    val spent = (ui.shop?.spentThisWeekPaise ?: 0).toLong()
    PaperChit {
        Text(stringResource(R.string.books_reorder_budget, formatRupees(budget)), style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(R.string.books_reorder_spent, formatRupees(spent), formatRupees(order.budgetLeftPaise)),
            style = MaterialTheme.typography.bodyMedium.tabularFigures(),
            color = StockbridgeTheme.colors.inkSoft
        )
        BudgetBar(budget, spent, order.totalPaise, Modifier.padding(top = spacing.s))
        if (order.overPaise > 0) {
            StatusTag(
                stringResource(R.string.books_reorder_over_tag),
                TagTone.Error,
                DsR.drawable.sb_ic_warning,
                Modifier.padding(top = spacing.s)
            )
        }
    }
}

/**
 * One ruled ledger bar: what is spent in ink, this order after it, and anything past the budget in munim red. The
 * words above carry the same numbers, so colour is never the only signal.
 */
@Composable
fun BudgetBar(budgetPaise: Long, spentPaise: Long, orderPaise: Long, modifier: Modifier = Modifier) {
    val colors = StockbridgeTheme.colors
    val track = MaterialTheme.colorScheme.surfaceContainerHigh
    val desc =
        stringResource(R.string.books_reorder_bar_desc, formatRupees(budgetPaise), formatRupees(spentPaise), formatRupees(orderPaise))
    Canvas(modifier.fillMaxWidth().height(StockbridgeTheme.spacing.m).semantics { contentDescription = desc }) {
        val whole = maxOf(budgetPaise, spentPaise + orderPaise).coerceAtLeast(1).toFloat()
        val w = size.width
        val h = size.height
        fun x(p: Long) = w * (p.toFloat() / whole)
        drawRect(track, size = size)
        val spentEnd = x(minOf(spentPaise, budgetPaise))
        drawRect(colors.ink, size = size.copy(width = spentEnd))
        val inside = (minOf(spentPaise + orderPaise, budgetPaise) - minOf(spentPaise, budgetPaise)).coerceAtLeast(0)
        drawRect(colors.haldi, topLeft = Offset(spentEnd, 0f), size = size.copy(width = x(inside)))
        val overStart = x(budgetPaise)
        if (spentPaise + orderPaise > budgetPaise) {
            drawRect(colors.munim, topLeft = Offset(overStart, 0f), size = size.copy(width = w - overStart))
        }
        // The budget line itself, ruled across the bar.
        drawLine(colors.ink, Offset(overStart.coerceAtMost(w - 1f), 0f), Offset(overStart.coerceAtMost(w - 1f), h), strokeWidth = 2f)
    }
}

@Composable
private fun ItemRow(item: OrderItem, qty: Int, actions: ReorderActions, enabled: Boolean) {
    val spacing = StockbridgeTheme.spacing
    val amount = formatRupees(item.amountFor(qty))
    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(spacing.m)) {
            packPhoto(item.itemId)?.let { Image(painterResource(it), contentDescription = null, modifier = Modifier.size(spacing.xxxl)) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                Text(item.name, style = MaterialTheme.typography.titleMedium)
                item.daysOfCover?.let {
                    Text(
                        stringResource(R.string.books_reorder_cover, coverText(it)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = StockbridgeTheme.colors.inkSoft
                    )
                }
                Text(
                    stringResource(R.string.books_reorder_each, formatRupees(item.unitPricePaise)),
                    style = MaterialTheme.typography.bodyMedium.tabularFigures(),
                    color = StockbridgeTheme.colors.inkSoft
                )
            }
            Text(amount, style = MaterialTheme.typography.titleMedium.tabularFigures())
        }
        if (item.takeBack > 0) {
            StatusTag(stringResource(R.string.books_reorder_nearby), TagTone.Info, DsR.drawable.sb_ic_handshake)
            Text(
                stringResource(R.string.books_reorder_nearby_desc, item.takeBack),
                style = MaterialTheme.typography.bodySmall,
                color = StockbridgeTheme.colors.inkSoft
            )
        }
        Stepper(
            qty,
            onMinus = { actions.change(item.itemId, -1) },
            onPlus = { actions.change(item.itemId, 1) },
            minusLabel = stringResource(R.string.books_reorder_less, item.name),
            plusLabel = stringResource(R.string.books_reorder_more, item.name),
            enabled = enabled
        )
        HorizontalDivider(color = StockbridgeTheme.colors.rule)
    }
}

private fun coverText(days: Double): String = if (days >= 10 ||
    days % 1.0 == 0.0
) {
    days.toInt().toString()
} else {
    "%.1f".format(java.util.Locale.ROOT, days)
}

@Composable
private fun Footer(ui: ReorderUi, order: Order, actions: ReorderActions) {
    val spacing = StockbridgeTheme.spacing
    Column(verticalArrangement = Arrangement.spacedBy(spacing.s)) {
        Text(
            stringResource(R.string.books_reorder_total),
            style = MaterialTheme.typography.labelLarge,
            color = StockbridgeTheme.colors.inkSoft
        )
        AmountText(order.totalPaise)
        if (order.overPaise > 0) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                shape = MaterialTheme.shapes.medium
            ) {
                Text(
                    stringResource(R.string.books_reorder_over, formatRupees(order.overPaise)),
                    Modifier.padding(spacing.m),
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        } else {
            Text(
                stringResource(R.string.books_reorder_left_after, formatRupees(order.leftAfterPaise)),
                style = MaterialTheme.typography.bodyLarge.tabularFigures()
            )
        }
        problemText(ui.problem)?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        StockbridgeButton(
            stringResource(R.string.books_reorder_send),
            actions::send,
            Modifier.fillMaxWidth(),
            enabled = order.canSend && !ui.sending,
            confirms = true
        )
        if (order.canSendAnyway) {
            StockbridgeButton(
                stringResource(R.string.books_reorder_send_anyway),
                actions::askAnyway,
                Modifier.fillMaxWidth(),
                kind = ButtonKind.Outlined,
                enabled = !ui.sending
            )
        }
    }
}

@Composable
private fun problemText(p: SendProblem?): String? = when (p) {
    SendProblem.BudgetChanged -> stringResource(R.string.books_reorder_budget_changed)
    SendProblem.Stale, SendProblem.AlreadySent -> stringResource(R.string.books_reorder_stale)
    SendProblem.Offline -> stringResource(R.string.books_reorder_offline)
    SendProblem.Failed -> stringResource(R.string.books_reorder_failed)
    null -> null
}

@Composable
private fun Sent(ui: ReorderUi) {
    val spacing = StockbridgeTheme.spacing
    val sent = ui.sent ?: return
    Column(
        Modifier.padding(start = LedgerMargin.contentStart, end = spacing.gutter, top = spacing.xl),
        verticalArrangement = Arrangement.spacedBy(spacing.m)
    ) {
        RubberStamp(stringResource(R.string.books_reorder_sent_stamp), StampTone.Yes, land = true)
        Text(stringResource(R.string.books_reorder_sent_title), style = MaterialTheme.typography.headlineSmall)
        AmountText(sent.totalPaise.toLong())
        ui.vanDay?.let { Text(stringResource(R.string.books_reorder_sent_body, dayLabel(it)), style = MaterialTheme.typography.bodyLarge) }
    }
}
