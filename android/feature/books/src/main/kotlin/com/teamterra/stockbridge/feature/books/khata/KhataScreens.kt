package com.teamterra.stockbridge.feature.books.khata

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.teamterra.stockbridge.core.designsystem.R as DsR
import com.teamterra.stockbridge.core.designsystem.component.AmountText
import com.teamterra.stockbridge.core.designsystem.component.AnswerChips
import com.teamterra.stockbridge.core.designsystem.component.ButtonKind
import com.teamterra.stockbridge.core.designsystem.component.EmptyState
import com.teamterra.stockbridge.core.designsystem.component.ErrorState
import com.teamterra.stockbridge.core.designsystem.component.LedgerMargin
import com.teamterra.stockbridge.core.designsystem.component.LoadingState
import com.teamterra.stockbridge.core.designsystem.component.PaperChit
import com.teamterra.stockbridge.core.designsystem.component.RedHand
import com.teamterra.stockbridge.core.designsystem.component.RewrittenAmount
import com.teamterra.stockbridge.core.designsystem.component.SimulatedTag
import com.teamterra.stockbridge.core.designsystem.component.StatusTag
import com.teamterra.stockbridge.core.designsystem.component.StockbridgeButton
import com.teamterra.stockbridge.core.designsystem.component.TagTone
import com.teamterra.stockbridge.core.designsystem.component.formatRupees
import com.teamterra.stockbridge.core.designsystem.component.ledgerPaper
import com.teamterra.stockbridge.core.designsystem.component.paperFieldColors
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.designsystem.theme.animatedSelectionShape
import com.teamterra.stockbridge.core.designsystem.theme.tabularFigures
import com.teamterra.stockbridge.core.ui.InfoButton
import com.teamterra.stockbridge.core.ui.SbTopBar
import com.teamterra.stockbridge.feature.books.R
import com.teamterra.stockbridge.feature.books.dateLabel
import com.teamterra.stockbridge.feature.counter.speech.StopReason

/** What the khata list asks of its screen: kept apart so previews and tests can drive it. */
interface KhataActions {
    fun retry()

    fun add(label: String, signedPaise: Long)

    fun holdStart(hasPermission: Boolean)

    fun holdEnd()

    fun saveHeard()

    fun dismissVoice()

    fun savedShown()
}

@Composable
fun KhataRoute(onBack: () -> Unit, openCustomer: (String) -> Unit) {
    val vm: KhataViewModel = hiltViewModel()
    val ui by vm.ui.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        vm.refresh()
        onPauseOrDispose {}
    }
    val actions =
        remember(vm) {
            object : KhataActions {
                override fun retry() = vm.refresh()

                override fun add(label: String, signedPaise: Long) = vm.add(label, signedPaise)

                override fun holdStart(hasPermission: Boolean) = vm.holdStart(hasPermission)

                override fun holdEnd() = vm.holdEnd()

                override fun saveHeard() = vm.saveHeard()

                override fun dismissVoice() = vm.dismissVoice()

                override fun savedShown() = vm.clearSave()
            }
        }
    KhataScreen(ui, actions, onBack, openCustomer)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KhataScreen(ui: KhataUi, actions: KhataActions, onBack: () -> Unit, openCustomer: (String) -> Unit, startOpen: Boolean = false) {
    val spacing = StockbridgeTheme.spacing
    var adding by rememberSaveable { mutableStateOf(startOpen) }
    val snackbar = remember { SnackbarHostState() }
    SaveSnack(ui.save, snackbar, actions::savedShown)
    // A saved or queued entry closes the sheet; a failure keeps it open to try again.
    LaunchedEffect(ui.save) { if (ui.save == SaveState.Saved || ui.save == SaveState.Queued) adding = false }
    Scaffold(
        topBar = {
            SbTopBar(stringResource(R.string.books_khata_title), onBack = onBack) {
                InfoButton(
                    title = stringResource(R.string.books_khata_info_title),
                    points =
                        listOf(
                            stringResource(R.string.books_khata_info_1),
                            stringResource(R.string.books_khata_info_2),
                            stringResource(R.string.books_khata_info_3)
                        )
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            if (ui.load == KhataLoad.Ready) {
                ExtendedFloatingActionButton(
                    onClick = { adding = true },
                    icon = { Icon(painterResource(DsR.drawable.sb_ic_add), contentDescription = null) },
                    text = { Text(stringResource(R.string.books_khata_add)) }
                )
            }
        }
    ) { padding ->
        val list = rememberLazyListState()
        Column(Modifier.padding(padding).fillMaxSize().ledgerPaper(list)) {
            val statePad = Modifier.padding(start = LedgerMargin.contentStart, end = spacing.gutter, top = spacing.l, bottom = spacing.l)
            when (ui.load) {
                KhataLoad.Loading -> LoadingState(statePad)

                KhataLoad.Failed ->
                    ErrorState(
                        stringResource(R.string.books_couldnt_load),
                        stringResource(R.string.books_couldnt_load_body),
                        statePad,
                        onRetry = actions::retry
                    )

                KhataLoad.NotOurs ->
                    EmptyState(
                        stringResource(R.string.books_khata_title),
                        stringResource(R.string.books_khata_not_ours),
                        statePad
                    )

                KhataLoad.Ready -> KhataList(ui, openCustomer, list)
            }
        }
    }
    if (adding) {
        ModalBottomSheet(onDismissRequest = {
            actions.dismissVoice()
            adding = false
        }) {
            NewEntrySheet(ui, actions)
        }
    }
}

@Composable
private fun KhataList(ui: KhataUi, openCustomer: (String) -> Unit, list: LazyListState) {
    val spacing = StockbridgeTheme.spacing
    val book = ui.book ?: return
    val customers = KhataMath.customers(book)
    if (customers.isEmpty()) {
        EmptyState(
            stringResource(R.string.books_khata_empty_title),
            stringResource(R.string.books_khata_empty_body),
            Modifier.padding(start = LedgerMargin.contentStart, end = spacing.gutter, top = spacing.l, bottom = spacing.l)
        )
        return
    }
    LazyColumn(
        state = list,
        contentPadding = PaddingValues(
            start = LedgerMargin.contentStart,
            end = spacing.gutter,
            top = spacing.l,
            bottom =
                spacing.xxxl + spacing.xxxl
        ),
        verticalArrangement = Arrangement.spacedBy(spacing.xs)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                AmountText(book.totalDuePaise.toLong())
                Text(
                    if (customers.size == 1) {
                        stringResource(R.string.books_khata_due_from_one)
                    } else {
                        stringResource(R.string.books_khata_due_from, customers.size)
                    },
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    stringResource(R.string.books_khata_only_you),
                    style = MaterialTheme.typography.bodyMedium,
                    color = StockbridgeTheme.colors.inkSoft
                )
                Spacer(Modifier.padding(spacing.xs))
                HorizontalDivider(color = StockbridgeTheme.colors.rule)
            }
        }
        items(customers, key = { it.label }) { c -> CustomerRow(c, Modifier.animateItem()) { openCustomer(c.label) } }
    }
}

@Composable
private fun CustomerRow(c: Customer, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val spacing = StockbridgeTheme.spacing
    val desc = stringResource(R.string.books_khata_customer_desc, c.label, formatRupees(c.duePaise))
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = spacing.touchTarget)
            .clickable(onClickLabel = desc, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = desc }
            .padding(vertical = spacing.s),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(c.label, style = MaterialTheme.typography.titleMedium)
            c.since?.let {
                Text(
                    stringResource(R.string.books_khata_since, dateLabel(it)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = StockbridgeTheme.colors.inkSoft
                )
            }
        }
        AmountText(c.duePaise, style = MaterialTheme.typography.titleLarge)
        Icon(painterResource(DsR.drawable.sb_ic_chevron_right), contentDescription = null, tint = StockbridgeTheme.colors.inkSoft)
    }
}

/** New udhar: type the name and the amount, or hold and say it. What was said is read back before it's saved. */
@Composable
internal fun NewEntrySheet(ui: KhataUi, actions: KhataActions) {
    val spacing = StockbridgeTheme.spacing
    var name by rememberSaveable { mutableStateOf("") }
    var amount by rememberSaveable { mutableStateOf("") }
    val names = ui.book?.let(KhataMath::names).orEmpty().take(MAX_CHIPS)
    val paise = KhataMath.typedPaise(amount)
    val ready = name.isNotBlank() && paise != null && ui.save != SaveState.Saving
    Column(
        Modifier.fillMaxWidth().padding(horizontal = spacing.gutter).padding(bottom = spacing.xl),
        verticalArrangement = Arrangement.spacedBy(spacing.m)
    ) {
        Text(stringResource(R.string.books_khata_add), style = MaterialTheme.typography.titleLarge)
        HoldToSay(ui.voice, actions)
        when (val v = ui.voice) {
            is Voice.Heard -> HeardCard(v, ui.save == SaveState.Saving, actions)
            else -> Unit
        }
        OutlinedTextField(
            colors = paperFieldColors(),
            value = name,
            onValueChange = { name = it.take(NAME_MAX) },
            label = { Text(stringResource(R.string.books_khata_name)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        if (names.isNotEmpty()) {
            AnswerChips(names, names.indexOf(name.trim()).takeIf { it >= 0 }, { name = names[it] })
        }
        OutlinedTextField(
            colors = paperFieldColors(),
            value = amount,
            onValueChange = { amount = it.filter { c -> c.isDigit() || c == '.' }.take(AMOUNT_CHARS) },
            label = { Text(stringResource(R.string.books_khata_amount)) },
            prefix = { Text(stringResource(R.string.books_rupee_prefix)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.s)) {
            StockbridgeButton(
                stringResource(R.string.books_khata_udhar_given),
                { KhataMath.signed(paise ?: 0, Direction.Udhar)?.let { actions.add(name, it) } },
                Modifier.weight(1f),
                enabled = ready,
                confirms = true
            )
            StockbridgeButton(
                stringResource(R.string.books_khata_got_paid),
                { KhataMath.signed(paise ?: 0, Direction.Paid)?.let { actions.add(name, it) } },
                Modifier.weight(1f),
                kind = ButtonKind.Tonal,
                enabled = ready,
                confirms = true
            )
        }
        if (ui.save == SaveState.Failed) {
            Text(
                stringResource(R.string.books_khata_failed),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

/** Hold and say "Sharma ji 120 udhar". TalkBack and Switch Access: one tap starts, the next stops. */
@Composable
private fun HoldToSay(voice: Voice, actions: KhataActions) {
    val spacing = StockbridgeTheme.spacing
    val context = LocalContext.current
    val listening = voice is Voice.Listening || voice == Voice.Checking
    val hint = stringResource(R.string.books_khata_hold_hint)
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val granted = { context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED }
    val container = if (listening) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer
    val content = if (listening) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = spacing.touchTarget + spacing.l)
            .clip(animatedSelectionShape(listening, spacing.touchTarget + spacing.l))
            .background(container)
            .pointerInput(Unit) {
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
                onClick {
                    when {
                        !granted() -> askMic.launch(Manifest.permission.RECORD_AUDIO)
                        listening -> actions.holdEnd()
                        else -> actions.holdStart(true)
                    }
                    true
                }
            }
            .padding(spacing.m),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painterResource(DsR.drawable.sb_ic_mic), contentDescription = null, tint = content)
        Spacer(Modifier.width(spacing.m))
        Column {
            Text(stringResource(R.string.books_khata_hold), style = MaterialTheme.typography.titleMedium, color = content)
            Text(voiceLine(voice) ?: hint, style = MaterialTheme.typography.bodyMedium, color = content)
        }
    }
}

@Composable
private fun voiceLine(v: Voice): String? = when (v) {
    Voice.Checking -> stringResource(R.string.books_khata_checking)

    is Voice.Listening -> v.partial ?: stringResource(R.string.books_khata_listening)

    Voice.Reading -> stringResource(R.string.books_loading)

    Voice.NotUnderstood -> stringResource(R.string.books_khata_not_understood)

    Voice.Offline -> stringResource(R.string.books_khata_voice_offline)

    is Voice.Blocked -> stringResource(
        when (v.reason) {
            StopReason.NoPermission, StopReason.RecognizerPermission -> R.string.books_khata_mic_permission
            StopReason.NoConsent -> R.string.books_khata_mic_consent
            else -> R.string.books_khata_mic_failed
        }
    )

    Voice.Failed -> stringResource(R.string.books_khata_mic_failed)

    Voice.Idle, is Voice.Heard -> null
}

/** The words read back as an entry. Nothing is written until the owner taps Save. */
@Composable
private fun HeardCard(v: Voice.Heard, saving: Boolean, actions: KhataActions) {
    val spacing = StockbridgeTheme.spacing
    val p = v.parsed
    val amount = formatRupees(kotlin.math.abs(p.amountPaise.toLong()))
    PaperChit {
        Text(
            stringResource(R.string.books_khata_heard_check),
            style = MaterialTheme.typography.labelLarge,
            color = StockbridgeTheme.colors.inkSoft
        )
        Text(
            if (p.amountPaise >= 0) {
                stringResource(R.string.books_khata_heard_udhar, p.customerLabel, amount)
            } else {
                stringResource(R.string.books_khata_heard_paid, p.customerLabel, amount)
            },
            style = MaterialTheme.typography.titleLarge.tabularFigures()
        )
        Spacer(Modifier.padding(spacing.xs))
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.s)) {
            StockbridgeButton(
                stringResource(R.string.books_khata_save),
                actions::saveHeard,
                Modifier.weight(1f),
                enabled = !saving,
                confirms = true
            )
            StockbridgeButton(stringResource(R.string.books_cancel), actions::dismissVoice, Modifier.weight(1f), kind = ButtonKind.Outlined)
        }
    }
}

@Composable
private fun SaveSnack(save: SaveState?, host: SnackbarHostState, shown: () -> Unit) {
    val saved = stringResource(R.string.books_khata_saved)
    val queued = stringResource(R.string.books_khata_queued)
    LaunchedEffect(save) {
        val text =
            when (save) {
                SaveState.Saved -> saved
                SaveState.Queued -> queued
                else -> return@LaunchedEffect
            }
        shown()
        host.showSnackbar(text)
    }
}

// ---------------------------------------------------------------- one customer

interface CustomerActions {
    fun retry()

    fun gotPaid(paise: Long)

    fun remind()

    fun savedShown()
}

@Composable
fun KhataCustomerRoute(onBack: () -> Unit) {
    val vm: KhataCustomerViewModel = hiltViewModel()
    val ui by vm.ui.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        vm.refresh()
        onPauseOrDispose {}
    }
    val actions =
        remember(vm) {
            object : CustomerActions {
                override fun retry() = vm.refresh()

                override fun gotPaid(paise: Long) = vm.gotPaid(paise)

                override fun remind() = vm.remind()

                override fun savedShown() = vm.clearSave()
            }
        }
    KhataCustomerScreen(ui, actions, onBack)
}

@Composable
fun KhataCustomerScreen(ui: CustomerUi, actions: CustomerActions, onBack: () -> Unit) {
    val spacing = StockbridgeTheme.spacing
    var paying by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    SaveSnack(ui.save, snackbar, actions::savedShown)
    Scaffold(topBar = { SbTopBar(ui.label, onBack = onBack) }, snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        val list = rememberLazyListState()
        Column(Modifier.padding(padding).fillMaxSize().ledgerPaper(list)) {
            val statePad = Modifier.padding(start = LedgerMargin.contentStart, end = spacing.gutter, top = spacing.l, bottom = spacing.l)
            when (ui.load) {
                KhataLoad.Loading -> LoadingState(statePad)

                KhataLoad.Failed -> ErrorState(
                    stringResource(R.string.books_couldnt_load),
                    stringResource(R.string.books_couldnt_load_body),
                    statePad,
                    onRetry = actions::retry
                )

                KhataLoad.NotOurs ->
                    EmptyState(
                        stringResource(R.string.books_khata_title),
                        stringResource(R.string.books_khata_not_ours),
                        statePad
                    )

                KhataLoad.Ready -> CustomerLedger(ui, actions, list) { paying = true }
            }
        }
    }
    if (paying) {
        GotPaidDialog(KhataMath.settlePrefill(ui.due), { paying = false }) {
            paying = false
            actions.gotPaid(it)
        }
    }
}

@Composable
private fun CustomerLedger(ui: CustomerUi, actions: CustomerActions, list: LazyListState, onPaid: () -> Unit) {
    val spacing = StockbridgeTheme.spacing
    LazyColumn(
        state = list,
        contentPadding = PaddingValues(start = LedgerMargin.contentStart, end = spacing.gutter, top = spacing.l, bottom = spacing.xxl),
        verticalArrangement = Arrangement.spacedBy(spacing.xs)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.s)) {
                Text(
                    stringResource(if (ui.due > 0) R.string.books_khata_due_now else R.string.books_khata_settled),
                    style = MaterialTheme.typography.labelLarge,
                    color = StockbridgeTheme.colors.inkSoft
                )
                // A payment or a new entry corrects the balance as a ledger does: struck and rewritten (task 24c).
                RewrittenAmount(ui.due.coerceAtLeast(0), key = ui.label)
                if (ui.due > 0) {
                    StockbridgeButton(
                        stringResource(R.string.books_khata_got_paid),
                        onPaid,
                        Modifier.fillMaxWidth(),
                        enabled =
                            ui.save != SaveState.Saving
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.s)) {
                        StockbridgeButton(
                            stringResource(R.string.books_khata_remind),
                            actions::remind,
                            Modifier.weight(1f),
                            kind = ButtonKind.Outlined
                        )
                        SimulatedTag()
                    }
                    if (ui.reminded) RedHand(stringResource(R.string.books_khata_reminded))
                }
                if (ui.save == SaveState.Failed) {
                    Text(stringResource(R.string.books_khata_failed), color = MaterialTheme.colorScheme.error)
                }
                HorizontalDivider(color = StockbridgeTheme.colors.rule)
            }
        }
        items(ui.lines, key = { it.id }) { LedgerRow(it, Modifier.animateItem()) }
    }
}

@Composable
private fun LedgerRow(l: LedgerLine, modifier: Modifier = Modifier) {
    val spacing = StockbridgeTheme.spacing
    val kind = stringResource(
        when {
            l.isPayment -> R.string.books_khata_paid
            l.isBillCorrection -> R.string.books_khata_bill_changed
            else -> R.string.books_khata_udhar
        }
    )
    val amount = formatRupees(kotlin.math.abs(l.amountPaise))
    val date = dateLabel(l.at)
    val desc = stringResource(R.string.books_khata_line_desc, date, kind, amount)
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = spacing.touchTarget)
            .semantics(mergeDescendants = true) { contentDescription = desc },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
            Text(date, style = MaterialTheme.typography.bodyMedium, color = StockbridgeTheme.colors.inkSoft)
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.s), verticalAlignment = Alignment.CenterVertically) {
                if (l.isPayment) {
                    StatusTag(kind, TagTone.Success, DsR.drawable.sb_ic_check_circle)
                } else {
                    Text(kind, style = MaterialTheme.typography.titleSmall)
                }
                if (l.fromBill) {
                    Text(
                        stringResource(R.string.books_khata_from_bill),
                        style = MaterialTheme.typography.bodySmall,
                        color = StockbridgeTheme.colors.inkSoft
                    )
                }
            }
        }
        Text(
            amount,
            style = MaterialTheme.typography.titleLarge.tabularFigures(),
            color = if (l.isPayment) StockbridgeTheme.colors.stamp else MaterialTheme.colorScheme.onSurface
        )
    }
}

/** Got paid: the full due already filled in; the owner can lower it for a part payment. */
@Composable
private fun GotPaidDialog(prefill: Long, onDismiss: () -> Unit, onSave: (Long) -> Unit) {
    var amount by rememberSaveable { mutableStateOf(KhataMath.typedOf(prefill)) }
    val paise = KhataMath.typedPaise(amount)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.books_khata_got_paid)) },
        text = {
            OutlinedTextField(
                colors = paperFieldColors(),
                value = amount,
                onValueChange = { amount = it.filter { c -> c.isDigit() || c == '.' }.take(AMOUNT_CHARS) },
                label = { Text(stringResource(R.string.books_khata_amount)) },
                prefix = { Text(stringResource(R.string.books_rupee_prefix)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
            )
        },
        confirmButton = {
            StockbridgeButton(stringResource(R.string.books_khata_save), { paise?.let(onSave) }, enabled = paise != null, confirms = true)
        },
        dismissButton = { StockbridgeButton(stringResource(R.string.books_cancel), onDismiss, kind = ButtonKind.Text) }
    )
}

private const val MAX_CHIPS = 6
private const val NAME_MAX = 60

// Six digits of rupees, a point and two of paise.
private const val AMOUNT_CHARS = 9
