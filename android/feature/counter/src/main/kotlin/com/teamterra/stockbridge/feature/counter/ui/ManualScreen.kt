package com.teamterra.stockbridge.feature.counter.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.teamterra.stockbridge.core.designsystem.R as DsR
import com.teamterra.stockbridge.core.designsystem.component.AmountText
import com.teamterra.stockbridge.core.designsystem.component.ButtonKind
import com.teamterra.stockbridge.core.designsystem.component.LedgerMargin
import com.teamterra.stockbridge.core.designsystem.component.PaperChit
import com.teamterra.stockbridge.core.designsystem.component.RedHand
import com.teamterra.stockbridge.core.designsystem.component.RubberStamp
import com.teamterra.stockbridge.core.designsystem.component.SimulatedTag
import com.teamterra.stockbridge.core.designsystem.component.StampTone
import com.teamterra.stockbridge.core.designsystem.component.StatusTag
import com.teamterra.stockbridge.core.designsystem.component.StockbridgeButton
import com.teamterra.stockbridge.core.designsystem.component.TagTone
import com.teamterra.stockbridge.core.designsystem.component.formatRupees
import com.teamterra.stockbridge.core.designsystem.component.ledgerPaper
import com.teamterra.stockbridge.core.designsystem.component.paperFieldColors
import com.teamterra.stockbridge.core.designsystem.component.tabContent
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.designsystem.theme.animatedSelectionShape
import com.teamterra.stockbridge.core.designsystem.theme.tabularFigures
import com.teamterra.stockbridge.core.ui.SbTopBar
import com.teamterra.stockbridge.feature.counter.MicState
import com.teamterra.stockbridge.feature.counter.R
import com.teamterra.stockbridge.feature.counter.data.BasketLine
import com.teamterra.stockbridge.feature.counter.data.CounterProblem
import com.teamterra.stockbridge.feature.counter.data.ManualDraft
import com.teamterra.stockbridge.feature.counter.data.ManualPayment
import com.teamterra.stockbridge.feature.counter.data.ManualSave
import com.teamterra.stockbridge.feature.counter.speech.StopReason

/**
 * Manual mode (task 21), to board 04 in the v2 paper look: the day's most-sold tiles, hold to say items, the bill with
 * steppers, and the payment panel. Two items and a payment already on the counter is three taps: tile, tile, Save.
 * [onBack]: shown as its own screen for one bill (from the Auto counter); null inside the Counter tab.
 */
@Composable
fun ManualRoute(
    onBack: (() -> Unit)?,
    openBill: (String) -> Unit,
    header: @Composable () -> Unit = {},
    footer: @Composable () -> Unit = {},
    vm: ManualViewModel = hiltViewModel()
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    LifecycleStartEffect(vm) {
        vm.shown(true)
        onStopOrDispose { vm.shown(false) }
    }
    ManualContent(ui, vm, onBack, openBill, header, footer)
}

@Composable
fun ManualContent(
    ui: ManualUi,
    actions: ManualActions,
    onBack: (() -> Unit)?,
    openBill: (String) -> Unit,
    header: @Composable () -> Unit = {},
    footer: @Composable () -> Unit = {}
) {
    val spacing = StockbridgeTheme.spacing
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize().ledgerPaper(scroll)) {
        if (onBack != null) SbTopBar(stringResource(R.string.manual_title), onBack = onBack)
        Column(
            Modifier
                .fillMaxSize()
                .then(if (onBack == null) Modifier.statusBarsPadding() else Modifier)
                .tabContent()
                .verticalScroll(scroll)
                .padding(start = LedgerMargin.contentStart, end = spacing.gutter, top = spacing.m, bottom = spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(spacing.l)
        ) {
            header()
            val enter = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
            val exit = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
            AnimatedContent(
                targetState = ui.step,
                contentKey = { it::class },
                transitionSpec = { fadeIn(enter) togetherWith fadeOut(exit) },
                label = "manualStep"
            ) { step ->
                Column(verticalArrangement = Arrangement.spacedBy(spacing.l)) {
                    when (step) {
                        ManualStep.Building, ManualStep.Saving -> Building(ui, actions, saving = step == ManualStep.Saving)
                        ManualStep.CashConfirm -> CashConfirm(ui, actions)
                        is ManualStep.Done -> Done(ui, step.result, actions, openBill)
                    }
                }
            }
            footer()
        }
    }
}

// ---------------------------------------------------------------- building the bill

@Composable
private fun Building(ui: ManualUi, actions: ManualActions, saving: Boolean) {
    ui.notice?.let { Notice(it) }
    Tiles(ui, actions)
    MicLine(ui)
    Asking(ui, actions)
    BillLines(ui, actions, saving)
    PaymentPanel(ui, actions, saving)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Tiles(ui: ManualUi, actions: ManualActions) {
    val spacing = StockbridgeTheme.spacing
    var allItems by rememberSaveable { mutableStateOf(false) }
    Text(
        stringResource(R.string.manual_quick),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.semantics { heading() }
    )
    val cells = ui.tiles.map { Cell.Item(it) } + Cell.Say + Cell.All
    Column(verticalArrangement = Arrangement.spacedBy(spacing.s)) {
        cells.chunked(COLUMNS).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.s)) {
                row.forEach { cell ->
                    val m = Modifier.weight(1f)
                    when (cell) {
                        is Cell.Item -> ItemTile(ui, cell.itemId, actions, m)
                        Cell.Say -> SayTile(ui, actions, m)
                        Cell.All -> MoreTile(m) { allItems = true }
                    }
                }
                repeat(COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    if (allItems) ItemPickerSheet(ui.catalogue, ui.draft::qtyOf, onPick = actions::tap, onDismiss = { allItems = false })
}

private sealed interface Cell {
    data class Item(val itemId: String) : Cell

    data object Say : Cell

    data object All : Cell
}

/** A most-sold item: a tap adds one, a long press takes one away; the chosen tile morphs and shows its count. */
@Composable
private fun ItemTile(ui: ManualUi, itemId: String, actions: ManualActions, modifier: Modifier) {
    val spacing = StockbridgeTheme.spacing
    val haptics = LocalHapticFeedback.current
    val count = ui.draft.qtyOf(itemId)
    val selected = count > 0
    val item = ui.catalogue[itemId]
    val name = item?.name ?: itemId
    val desc = stringResource(R.string.manual_tile_desc, name, item?.pack.orEmpty(), count)
    val shape = animatedSelectionShape(selected, tileMin())
    Column(
        modifier
            .heightIn(min = tileMin())
            .clip(shape)
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else StockbridgeTheme.colors.card)
            .border(BorderStroke(LedgerMargin.hairline, StockbridgeTheme.colors.rule), shape)
            .combinedClickable(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    actions.tap(itemId)
                },
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    actions.takeOne(itemId)
                },
                onClickLabel = stringResource(R.string.manual_tile_add)
            )
            .semantics(mergeDescendants = true) { contentDescription = desc }
            .padding(spacing.s)
            .testTag("tile-$itemId"),
        verticalArrangement = Arrangement.spacedBy(spacing.xxs)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 2, modifier = Modifier.weight(1f))
            packPhoto(itemId)?.let { Image(painterResource(it), contentDescription = null, modifier = Modifier.size(spacing.xl)) }
        }
        Text(item?.pack.orEmpty(), style = MaterialTheme.typography.bodySmall, color = StockbridgeTheme.colors.inkSoft, maxLines = 1)
        val price = ui.priceOf(itemId)?.let(::formatRupees).orEmpty()
        Text(
            if (selected) stringResource(R.string.manual_tile_count, price, count) else price,
            style = MaterialTheme.typography.labelLarge.tabularFigures(),
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
        )
    }
}

/** Hold to say the items. Waits while Auto has the mic. */
@Composable
private fun SayTile(ui: ManualUi, actions: ManualActions, modifier: Modifier) {
    val spacing = StockbridgeTheme.spacing
    val context = LocalContext.current
    val enabled = !ui.autoListening && ui.micConsent
    val listening = ui.mic is MicState.Listening || ui.mic == MicState.Checking
    val hint = stringResource(R.string.manual_say_hint)
    // Android's own mic permission is asked on the first hold; the server's consent is asked by the mic gate.
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val granted = { context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED }
    Column(
        modifier
            .heightIn(min = tileMin())
            .clip(animatedSelectionShape(listening, tileMin()))
            .background(if (listening) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures(onPress = {
                    if (!granted()) {
                        askMic.launch(Manifest.permission.RECORD_AUDIO)
                        return@detectTapGestures
                    }
                    actions.holdStart(true)
                    tryAwaitRelease()
                    actions.holdEnd()
                })
            }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = hint
                // TalkBack and Switch Access can't hold: a double tap starts listening, the next one stops it.
                if (enabled) {
                    onClick {
                        when {
                            !granted() -> askMic.launch(Manifest.permission.RECORD_AUDIO)
                            listening -> actions.holdEnd()
                            else -> actions.holdStart(true)
                        }
                        true
                    }
                }
            }
            .padding(spacing.s)
            .testTag("say-items"),
        verticalArrangement = Arrangement.spacedBy(spacing.xs)
    ) {
        val tint = if (listening) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer
        Icon(painterResource(DsR.drawable.sb_ic_mic), contentDescription = null, tint = tint)
        Text(stringResource(R.string.manual_say), style = MaterialTheme.typography.titleSmall, color = tint)
        Text(
            stringResource(if (enabled) R.string.manual_say_hold else R.string.manual_say_off),
            style = MaterialTheme.typography.bodySmall,
            color = tint
        )
    }
}

@Composable
private fun MoreTile(modifier: Modifier, onClick: () -> Unit) {
    val spacing = StockbridgeTheme.spacing
    val moreShape = animatedSelectionShape(false, tileMin())
    Column(
        modifier
            .heightIn(min = tileMin())
            .clip(moreShape)
            .background(StockbridgeTheme.colors.card)
            .border(BorderStroke(LedgerMargin.hairline, StockbridgeTheme.colors.rule), moreShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(spacing.s)
            .testTag("all-items"),
        verticalArrangement = Arrangement.spacedBy(spacing.xs)
    ) {
        Icon(painterResource(DsR.drawable.sb_ic_add), contentDescription = null)
        Text(stringResource(R.string.manual_all_items), style = MaterialTheme.typography.titleSmall)
    }
}

/** Every catalogue item, searchable by name: for items beyond the tiles, and in the bill editor. Shared with Bills. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemPickerSheet(
    catalogue: Map<String, com.teamterra.stockbridge.core.model.api.CatalogueItemOut>,
    qtyOf: (String) -> Int,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val spacing = StockbridgeTheme.spacing
    var query by rememberSaveable { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = spacing.gutter), verticalArrangement = Arrangement.spacedBy(spacing.s)) {
            Text(stringResource(R.string.manual_all_items), style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
                colors = paperFieldColors(),
                value = query,
                onValueChange = { query = it },
                label = { Text(stringResource(R.string.manual_search)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            val shown =
                catalogue.values
                    .filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }
                    .sortedBy { it.name }
            LazyColumn(Modifier.fillMaxWidth().fillMaxHeight(SHEET_FRACTION)) {
                items(shown, key = { it.id }) { item ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = spacing.touchTarget)
                            .clickable { onPick(item.id) }
                            .padding(vertical = spacing.s),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            stringResource(R.string.manual_item_name, item.name, item.pack),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f)
                        )
                        val n = qtyOf(item.id)
                        if (n > 0) Text(stringResource(R.string.manual_times, n), style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.size(spacing.m))
                        Text(formatRupees(item.mrpPaise.toLong()), style = MaterialTheme.typography.bodyLarge.tabularFigures())
                    }
                }
            }
            StockbridgeButton(stringResource(R.string.manual_done), onDismiss, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.size(spacing.l))
        }
    }
}

/** What the mic is doing while the owner holds "Say items". */
@Composable
private fun MicLine(ui: ManualUi) {
    val text =
        when (val m = ui.mic) {
            MicState.Checking -> stringResource(R.string.manual_mic_checking)

            is MicState.Listening -> m.partial?.let { stringResource(R.string.counter_quote, it) }
                ?: stringResource(R.string.manual_speak_now)

            is MicState.Blocked -> stringResource(micBlocked(m.reason))

            MicState.Idle -> null
        } ?: ui.unread?.let { stringResource(R.string.manual_unread, it) } ?: return
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        color = if (ui.mic is MicState.Blocked ||
            ui.unread != null
        ) {
            MaterialTheme.colorScheme.error
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("mic-line")
    )
}

private fun micBlocked(r: StopReason): Int = when (r) {
    StopReason.NoPermission, StopReason.RecognizerPermission -> R.string.manual_mic_permission
    StopReason.NoConsent -> R.string.manual_mic_consent
    StopReason.ConsentUnverified -> R.string.manual_mic_unverified
    StopReason.NoRecognizer -> R.string.manual_mic_no_recognizer
    else -> R.string.manual_mic_failed
}

/** A spoken line whose pack is unclear: the shared one-tap question, then it joins the bill. */
@Composable
private fun Asking(ui: ManualUi, actions: ManualActions) {
    val q = ui.draft.asking.firstOrNull()
    val undo = ui.undo
    if (q == null && undo == null) return
    if (q == null) {
        UndoLine(seconds = UNDO_SECONDS, onUndo = actions::undoAnswer, key = undo.hashCode())
        return
    }
    val heard = q.heard ?: ui.label(q.candidates.first())
    OneTapQuestion(
        question = stringResource(R.string.manual_ask_pack, q.qty, heard),
        options = q.candidates.map { OneTapOption(it, ui.label(it), ui.priceOf(it)) },
        chosen = null,
        onPick = actions::answer,
        onUndo = null,
        onLater = actions::skipAsk,
        laterLabel = stringResource(R.string.manual_ask_skip)
    )
}

/** The bill: each line with a stepper, the running total, and Clear bill (off while the bill is being saved). */
@Composable
private fun BillLines(ui: ManualUi, actions: ManualActions, saving: Boolean) {
    val spacing = StockbridgeTheme.spacing
    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        Text(
            stringResource(R.string.manual_bill),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { heading() }
        )
        HorizontalDivider(thickness = LedgerMargin.hairline, color = StockbridgeTheme.colors.ink)
        if (ui.draft.lines.isEmpty()) {
            Text(
                stringResource(R.string.manual_bill_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = StockbridgeTheme.colors.inkSoft
            )
        }
        ui.draft.lines.forEach { line ->
            QtyLine(ui.label(line.itemId), line.qty, ui.priceOf(line.itemId), line.itemId, onQty = { actions.setQty(line.itemId, it) })
        }
        ui.draft.totalPaise(ui::priceOf)?.takeIf { ui.draft.lines.isNotEmpty() }?.let { total ->
            HorizontalDivider(thickness = LedgerMargin.hairline, color = StockbridgeTheme.colors.ink)
            Row {
                Text(stringResource(R.string.manual_total), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(formatRupees(total), style = MaterialTheme.typography.titleLarge.tabularFigures(), fontWeight = FontWeight.ExtraBold)
            }
        }
        // Below the bill, at the thumb's side: a real button, never squeezed beside the heading at 200% font (p48).
        if (!ui.draft.isEmpty) {
            StockbridgeButton(
                stringResource(R.string.manual_clear),
                actions::clear,
                kind = ButtonKind.Outlined,
                enabled = !saving,
                modifier = Modifier.align(Alignment.End).testTag("clear-bill")
            )
        }
    }
}

/** One bill line: photo, name and price, a − / + stepper (48 dp), and the line amount. Shared with the bill editor. */
@Composable
fun QtyLine(name: String, qty: Int, unitPaise: Long?, itemId: String, onQty: (Int) -> Unit) {
    val spacing = StockbridgeTheme.spacing
    Row(
        Modifier.fillMaxWidth().heightIn(min = spacing.touchTarget).testTag("line-$itemId"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        packPhoto(itemId)?.let {
            Image(painterResource(it), contentDescription = null, modifier = Modifier.size(spacing.xl))
            Spacer(Modifier.size(spacing.s))
        }
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge)
            unitPaise?.let { Text(formatRupees(it), style = MaterialTheme.typography.bodySmall, color = StockbridgeTheme.colors.inkSoft) }
        }
        IconButton(onClick = { onQty(qty - 1) }, modifier = Modifier.testTag("minus-$itemId")) {
            Icon(painterResource(DsR.drawable.sb_ic_remove), contentDescription = stringResource(R.string.manual_less, name))
        }
        Text(
            qty.toString(),
            style = MaterialTheme.typography.titleMedium.tabularFigures(),
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        )
        IconButton(onClick = { onQty(qty + 1) }, modifier = Modifier.testTag("plus-$itemId")) {
            Icon(painterResource(DsR.drawable.sb_ic_add), contentDescription = stringResource(R.string.manual_more, name))
        }
        Text(
            unitPaise?.let { formatRupees(it * qty) }.orEmpty(),
            style = MaterialTheme.typography.titleMedium.tabularFigures(),
            fontWeight = FontWeight.Bold
        )
    }
}

/** How the customer paid: the UPI amount when it came, Save; or type the amount; or cash. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PaymentPanel(ui: ManualUi, actions: ManualActions, saving: Boolean) {
    val spacing = StockbridgeTheme.spacing
    var keypad by rememberSaveable { mutableStateOf(false) }
    val check = ui.draft.check(ui::priceOf)
    val p = ui.draft.payment
    PaperChit(Modifier.testTag("payment-panel")) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.s)) {
            Text(
                if (p == null) stringResource(R.string.manual_waiting_payment) else stringResource(R.string.manual_paid_by, paymentName(p)),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            if ((p as? ManualPayment.Waiting)?.simulated == true) SimulatedTag()
        }
        val big = p?.amountPaise ?: ui.draft.totalPaise(ui::priceOf)?.takeIf { ui.draft.lines.isNotEmpty() }
        big?.let { AmountText(it, style = MaterialTheme.typography.displaySmall.tabularFigures().copy(fontWeight = FontWeight.ExtraBold)) }
        if (p is ManualPayment.Late) {
            Text(
                stringResource(R.string.manual_late_note),
                style = MaterialTheme.typography.bodySmall,
                color = StockbridgeTheme.colors.inkSoft
            )
        }
        when (check) {
            is ManualDraft.Check.AddsUp -> StatusTag(
                stringResource(R.string.manual_adds_up),
                TagTone.Success,
                DsR.drawable.sb_ic_check_circle
            )

            is ManualDraft.Check.DoesNotAddUp -> RedHand(
                stringResource(R.string.manual_not_adding_up, formatRupees(check.totalPaise), formatRupees(check.paidPaise))
            )

            ManualDraft.Check.Asking -> Text(stringResource(R.string.manual_answer_first), style = MaterialTheme.typography.bodyMedium)

            else -> Unit
        }
        Spacer(Modifier.size(spacing.s))
        val ready = ui.draft.lines.isNotEmpty() && ui.draft.asking.isEmpty() && !saving
        FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.s), verticalArrangement = Arrangement.spacedBy(spacing.s)) {
            if (p != null) {
                StockbridgeButton(
                    stringResource(R.string.manual_save),
                    actions::saveUpi,
                    enabled = ready,
                    confirms = true,
                    modifier = Modifier.testTag("save")
                )
            }
            StockbridgeButton(
                stringResource(R.string.manual_cash),
                actions::askCash,
                kind = ButtonKind.Outlined,
                enabled = ready && check !is ManualDraft.Check.Unknown,
                modifier = Modifier.testTag("cash")
            )
            StockbridgeButton(
                stringResource(R.string.manual_type_amount),
                { keypad = true },
                kind = ButtonKind.Text,
                enabled = ready,
                modifier = Modifier.testTag("type-amount")
            )
        }
    }
    if (keypad) {
        AmountKeypad(
            itemsTotal = ui.draft.totalPaise(ui::priceOf),
            onSave = {
                keypad = false
                actions.typeAmount(it)
            },
            onDismiss = { keypad = false }
        )
    }
}

@Composable
private fun paymentName(p: ManualPayment): String = when (p) {
    is ManualPayment.Typed -> stringResource(R.string.manual_typed)
    is ManualPayment.Waiting -> appName(p.app)
    is ManualPayment.Late -> appName(p.app.wire)
}

/** The keypad sheet: digits only, ₹ fixed; over ₹10,000 asks once more. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AmountKeypad(itemsTotal: Long?, onSave: (Long) -> Unit, onDismiss: () -> Unit) {
    val spacing = StockbridgeTheme.spacing
    var digits by rememberSaveable { mutableStateOf("") }
    var sure by rememberSaveable { mutableStateOf(false) }
    val paise = digits.toLongOrNull()?.times(PAISE)
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = spacing.gutter), verticalArrangement = Arrangement.spacedBy(spacing.m)) {
            Text(stringResource(R.string.manual_amount_title), style = MaterialTheme.typography.titleLarge)
            itemsTotal?.let {
                Text(stringResource(R.string.manual_amount_sub, formatRupees(it)), style = MaterialTheme.typography.bodyMedium)
            }
            Text(
                stringResource(R.string.manual_rupee_amount, digits.ifEmpty { "0" }),
                style = MaterialTheme.typography.displayMedium.tabularFigures(),
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                textAlign = TextAlign.Center
            )
            KEYS.chunked(COLUMNS).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(spacing.s)) {
                    row.forEach { key ->
                        val m = Modifier.weight(1f)
                        when (key) {
                            "" -> Spacer(m)

                            BACK -> KeyButton(stringResource(R.string.manual_key_back), m) {
                                digits = digits.dropLast(1)
                                sure = false
                            }

                            else -> KeyButton(key, m) {
                                if (digits.length < MAX_DIGITS) digits = (digits + key).trimStart('0')
                                sure = false
                            }
                        }
                    }
                }
            }
            val large = (paise ?: 0) > LARGE_PAISE
            if (large && !sure) {
                Text(
                    stringResource(R.string.manual_amount_large),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            StockbridgeButton(
                stringResource(if (large && !sure) R.string.manual_amount_sure else R.string.manual_save),
                {
                    val amount = paise ?: return@StockbridgeButton
                    if (large && !sure) sure = true else onSave(amount)
                },
                enabled = paise != null && paise > 0,
                confirms = true,
                modifier = Modifier.fillMaxWidth().testTag("keypad-save")
            )
            Spacer(Modifier.size(spacing.l))
        }
    }
}

@Composable
private fun KeyButton(label: String, modifier: Modifier, onClick: () -> Unit) {
    StockbridgeButton(label, onClick, modifier = modifier, kind = ButtonKind.Tonal)
}

// ---------------------------------------------------------------- cash

/** "Paid in cash?": the big total, read aloud; Yes; or on the customer's khata. Cash bills stay editable from Bills. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CashConfirm(ui: ManualUi, actions: ManualActions) {
    val spacing = StockbridgeTheme.spacing
    val total = ui.draft.totalPaise(ui::priceOf) ?: return
    var khata by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    SpeakOnce(stringResource(R.string.cash_spoken, formatRupees(total)))
    PaperChit(Modifier.testTag("cash-confirm")) {
        Text(stringResource(R.string.cash_title), style = MaterialTheme.typography.titleLarge)
        Text(
            stringResource(R.string.cash_body),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(vertical = spacing.s)
        )
        ui.draft.lines.forEach { line ->
            Text(
                stringResource(R.string.counter_line, line.qty, ui.label(line.itemId)),
                style = MaterialTheme.typography.bodyLarge
            )
        }
        AmountText(total, style = MaterialTheme.typography.displayLarge.tabularFigures().copy(fontWeight = FontWeight.ExtraBold))
        if (!khata) {
            StockbridgeButton(
                stringResource(R.string.cash_yes, formatRupees(total)),
                { actions.confirmCash(null) },
                confirms = true,
                modifier = Modifier.fillMaxWidth().testTag("cash-yes")
            )
            StockbridgeButton(
                stringResource(R.string.cash_khata),
                { khata = true },
                kind = ButtonKind.Outlined,
                modifier = Modifier.fillMaxWidth().testTag("cash-khata")
            )
        } else {
            OutlinedTextField(
                colors = paperFieldColors(),
                value = name,
                onValueChange = { name = it.take(MAX_NAME) },
                label = { Text(stringResource(R.string.cash_khata_name)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                modifier = Modifier.fillMaxWidth().testTag("khata-name")
            )
            if (ui.khataNames.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.s), verticalArrangement = Arrangement.spacedBy(spacing.s)) {
                    ui.khataNames.take(MAX_NAMES).forEach { n ->
                        StockbridgeButton(n, { name = n }, kind = ButtonKind.Tonal)
                    }
                }
            }
            StockbridgeButton(
                stringResource(R.string.cash_khata_save, formatRupees(total)),
                { actions.confirmCash(name.trim()) },
                enabled = name.isNotBlank(),
                confirms = true,
                modifier = Modifier.fillMaxWidth().testTag("khata-save")
            )
        }
        StockbridgeButton(stringResource(R.string.cash_change), actions::backToItems, kind = ButtonKind.Outlined)
        Text(stringResource(R.string.cash_note), style = MaterialTheme.typography.bodySmall, color = StockbridgeTheme.colors.inkSoft)
    }
}

// ---------------------------------------------------------------- the answer

@Composable
private fun Done(ui: ManualUi, result: ManualSave, actions: ManualActions, openBill: (String) -> Unit) {
    val spacing = StockbridgeTheme.spacing
    when (result) {
        is ManualSave.Saved -> {
            val sale = result.sale
            val lines = sale.lines.map { BasketLine(it.itemId, it.qty, it.unitPricePaise.toLong(), differs = false) }
            val cash = sale.paymentSource == "cash"
            when (sale.status) {
                "flagged" -> {
                    RedHand(
                        stringResource(
                            R.string.counter_mismatch_note,
                            formatRupees(sale.totalPaise.toLong()),
                            formatRupees((sale.paidPaise ?: 0).toLong())
                        )
                    )
                    BasketChit(
                        stringResource(R.string.counter_bill),
                        lines,
                        ui::label,
                        ChitState.Open,
                        null,
                        totalPaise = sale.totalPaise.toLong()
                    )
                    RubberStamp(stringResource(R.string.counter_stamp_check), StampTone.Refused)
                    StockbridgeButton(stringResource(R.string.manual_fix_bill), {
                        openBill(sale.id)
                    }, modifier = Modifier.testTag("fix-bill"))
                }

                else -> {
                    BasketChit(
                        stringResource(R.string.counter_bill),
                        lines,
                        ui::label,
                        if (cash) ChitState.Open else ChitState.Paid,
                        null,
                        totalPaise = sale.totalPaise.toLong()
                    )
                    if (cash) RubberStamp(stringResource(R.string.counter_stamp_cash), StampTone.Yes, land = true)
                    Text(
                        stringResource(R.string.manual_saved, formatRupees(sale.totalPaise.toLong())),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.testTag("manual-saved").semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }
            }
        }

        ManualSave.Queued -> {
            RubberStamp(stringResource(R.string.counter_stamp_waiting), StampTone.Waiting)
            Text(stringResource(R.string.counter_queued), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                stringResource(R.string.counter_queued_body),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag("queued")
            )
        }

        is ManualSave.PaymentTaken -> {
            RedHand(stringResource(R.string.manual_payment_taken))
            result.saleId?.let { id -> StockbridgeButton(stringResource(R.string.manual_open_bill), { openBill(id) }) }
        }

        else -> Unit
    }
    Spacer(Modifier.size(spacing.s))
    StockbridgeButton(stringResource(R.string.counter_next), actions::next, kind = ButtonKind.Tonal, modifier = Modifier.testTag("next"))
}

@Composable
private fun Notice(n: ManualSave) {
    val text =
        when (n) {
            ManualSave.NeedsNetwork -> R.string.manual_needs_network

            ManualSave.PaymentDropped -> R.string.manual_payment_dropped

            ManualSave.TotalChanged -> R.string.manual_total_changed

            is ManualSave.Failed -> when (n.problem) {
                CounterProblem.ConsentOff -> R.string.counter_problem_consent
                CounterProblem.SignedOut -> R.string.counter_problem_signed_out
                CounterProblem.NotAllowed -> R.string.counter_problem_not_allowed
                else -> R.string.counter_problem_server
            }

            else -> return
        }
    StatusTag(stringResource(text), TagTone.Error, DsR.drawable.sb_ic_error, Modifier.testTag("notice"))
}

@Composable
private fun appName(wire: String): String = stringResource(
    when (wire) {
        "phonepe" -> R.string.counter_app_phonepe
        "gpay" -> R.string.counter_app_gpay
        "paytm" -> R.string.counter_app_paytm
        "bhim" -> R.string.counter_app_bhim
        else -> R.string.counter_app_simulated
    }
)

private const val COLUMNS = 3
private const val UNDO_SECONDS = 5
private const val PAISE = 100L
private const val LARGE_PAISE = 1_000_000L
private const val MAX_DIGITS = 6
private const val MAX_NAME = 60
private const val MAX_NAMES = 6
private const val BACK = "back"
private val KEYS = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "", "0", BACK)
private const val SHEET_FRACTION = 0.6f

/** A tile is tall enough for two lines of name, the pack and the price at 1x font; larger fonts grow it. */
@Composable
private fun tileMin() = with(StockbridgeTheme.spacing) { xxxl + xxl + s }
