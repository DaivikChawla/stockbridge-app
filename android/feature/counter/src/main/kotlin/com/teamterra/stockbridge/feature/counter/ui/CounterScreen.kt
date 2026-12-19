package com.teamterra.stockbridge.feature.counter.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.core.app.NotificationManagerCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.teamterra.stockbridge.core.data.onboarding.CounterMode
import com.teamterra.stockbridge.core.designsystem.R as DsR
import com.teamterra.stockbridge.core.designsystem.component.AmountText
import com.teamterra.stockbridge.core.designsystem.component.AnswerChips
import com.teamterra.stockbridge.core.designsystem.component.ButtonKind
import com.teamterra.stockbridge.core.designsystem.component.ErrorState
import com.teamterra.stockbridge.core.designsystem.component.LedgerMargin
import com.teamterra.stockbridge.core.designsystem.component.LoadingState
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
import com.teamterra.stockbridge.core.designsystem.component.paperSegmentColors
import com.teamterra.stockbridge.core.designsystem.component.rememberReducedMotion
import com.teamterra.stockbridge.core.designsystem.component.tabContent
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeShapeTokens
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.designsystem.theme.tabularFigures
import com.teamterra.stockbridge.core.model.api.SaleOut
import com.teamterra.stockbridge.core.ui.InfoButton
import com.teamterra.stockbridge.feature.counter.CounterService
import com.teamterra.stockbridge.feature.counter.R
import com.teamterra.stockbridge.feature.counter.data.Basket
import com.teamterra.stockbridge.feature.counter.data.BasketLine
import com.teamterra.stockbridge.feature.counter.data.Chosen
import com.teamterra.stockbridge.feature.counter.data.CounterCard
import com.teamterra.stockbridge.feature.counter.data.CounterProblem
import com.teamterra.stockbridge.feature.counter.data.CounterRules
import com.teamterra.stockbridge.feature.counter.data.ManualPayment
import com.teamterra.stockbridge.feature.counter.data.ModeHint
import com.teamterra.stockbridge.feature.counter.data.Outcome
import com.teamterra.stockbridge.feature.counter.data.PaymentView
import com.teamterra.stockbridge.feature.counter.data.Question
import com.teamterra.stockbridge.feature.counter.data.UnverifiedPayment
import com.teamterra.stockbridge.feature.counter.data.baskets
import com.teamterra.stockbridge.feature.counter.speech.EngineLabel
import com.teamterra.stockbridge.feature.counter.speech.ListenStatus
import com.teamterra.stockbridge.feature.counter.speech.StopReason
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

/** Where the counter sends the owner for the rest of the job. */
data class CounterNav(
    val openSettings: () -> Unit,
    val openBills: () -> Unit,
    val openManual: () -> Unit,
    /** Opens one bill in Bills (its detail and editor). */
    val openBill: (String) -> Unit = { openBills() }
)

/**
 * The Counter (Auto mode), built to `design/v2/final/boards/shop-counter.png`. One job: the bill being made now.
 * It starts the counter service only while it is on screen, and only after the owner's consent is saved and Android's
 * own permission is granted (prompt 19's order).
 */
@Composable
fun CounterRoute(nav: CounterNav, vm: CounterViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var micGranted by remember { mutableStateOf(context.has(Manifest.permission.RECORD_AUDIO)) }
    var notifyGranted by remember {
        mutableStateOf(Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || context.has(Manifest.permission.POST_NOTIFICATIONS))
    }
    var listenerOn by remember { mutableStateOf(context.listenerEnabled()) }
    var resumed by remember { mutableStateOf(false) }
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { micGranted = it }
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notifyGranted = it }

    LifecycleResumeEffect(Unit) {
        resumed = true
        micGranted = context.has(Manifest.permission.RECORD_AUDIO)
        listenerOn = context.listenerEnabled()
        onPauseOrDispose { resumed = false }
    }
    val canListen = ui.auto && micGranted
    LaunchedEffect(resumed, canListen, ui.listen, ui.stoppedByOwner) {
        // Never from Off: the mic opens only on the owner's own Start tap (task 31, consent). Only a counter the owner
        // started and a gate then stopped (consent back on) comes back by itself. A failing recognizer and the
        // owner's own Stop (screen or drawer) wait for Start, so nothing loops.
        if (shouldAutoStart(resumed, canListen, ui.stoppedByOwner, ui.listen)) {
            if (!CounterService.start(context)) vm.startRefused()
        }
    }

    val gates =
        Gates(
            manual = ui.consentsLoaded && ui.micConsent && !ui.auto,
            consentOff = ui.consentsLoaded && !ui.micConsent,
            micMissing = ui.auto && !micGranted,
            alertsMissing = ui.consentsLoaded && ui.alertsConsent && !listenerOn,
            notifyMissing = !notifyGranted && ui.listen !is ListenStatus.Off
        )
    val controls =
        ListenControls(
            canStart = canListen,
            pause = { CounterService.send(context, CounterService.ACTION_PAUSE) },
            resume = { CounterService.send(context, CounterService.ACTION_RESUME) },
            stop = { CounterService.send(context, CounterService.ACTION_STOP) },
            start = {
                vm.ownerStarts()
                if (canListen && !CounterService.start(context)) vm.startRefused()
            },
            allowMic = { askMic.launch(Manifest.permission.RECORD_AUDIO) },
            allowNotify = {
                if (Build.VERSION.SDK_INT >=
                    Build.VERSION_CODES.TIRAMISU
                ) {
                    askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            openAlerts = { context.openListenerSettings() }
        )
    if (ui.consentsLoaded && !ui.auto) {
        // Manual mode lives in the Counter tab (task 21): the same header with the mode switch, then the tiles.
        ManualRoute(onBack = null, openBill = nav.openBill, header = {
            Header(ui, controls, nav, vm)
            GateCards(gates.copy(manual = false), controls, nav)
            HintLine(ui, vm)
            ui.counter.problem?.let { ProblemLine(it) }
            NotSavedCard(ui.notSaved, nav)
            // An alert that needs the owner's yes must not sit unseen while Manual is open.
            ui.counter.unverified?.let { ConfirmPayment(it, vm) }
        }, footer = {
            // Demo mode: the panel works in Manual too, so a stage with both consents off can still show a bill (24c).
            if (ui.demo) {
                if (ui.counter.payment?.simulated == true) OutcomeSection(ui, vm, nav)
                DemoTools(ui, vm)
            }
        })
        return
    }
    CounterContent(ui, gates, controls, vm, nav)
}

/**
 * Whether the visible Counter starts listening by itself: on screen, allowed, not stopped by the owner, and either off
 * or stopped by a gate that has opened again. A failing recognizer and the owner's Stop wait for Start.
 */
internal fun shouldAutoStart(resumed: Boolean, canListen: Boolean, stoppedByOwner: Boolean, listen: ListenStatus): Boolean {
    val stale = (listen as? ListenStatus.Stopped)?.reason in RESTARTABLE
    return resumed && canListen && !stoppedByOwner && stale
}

/** What stands between the owner and Auto mode right now. */
data class Gates(
    val manual: Boolean = false,
    val consentOff: Boolean = false,
    val micMissing: Boolean = false,
    val alertsMissing: Boolean = false,
    val notifyMissing: Boolean = false
)

data class ListenControls(
    /** False while Android's mic permission is missing: the gate card asks for it instead. */
    val canStart: Boolean = true,
    val pause: () -> Unit = {},
    val resume: () -> Unit = {},
    val stop: () -> Unit = {},
    val start: () -> Unit = {},
    val allowMic: () -> Unit = {},
    val allowNotify: () -> Unit = {},
    val openAlerts: () -> Unit = {}
)

@Composable
fun CounterContent(ui: CounterUi, gates: Gates, controls: ListenControls, actions: CounterActions, nav: CounterNav) {
    val spacing = StockbridgeTheme.spacing
    val scroll = rememberScrollState()
    Column(
        Modifier
            .fillMaxSize()
            .ledgerPaper(scroll)
            .statusBarsPadding()
            .tabContent()
            .verticalScroll(scroll)
            .padding(start = LedgerMargin.contentStart, end = spacing.gutter, top = spacing.m, bottom = spacing.xxl),
        verticalArrangement = Arrangement.spacedBy(spacing.l)
    ) {
        Header(ui, controls, nav, actions)
        GateCards(gates, controls, nav)
        HintLine(ui, actions)
        ui.counter.problem?.let { ProblemLine(it) }
        NotSavedCard(ui.notSaved, nav)
        HandOffCard(ui.counter.handoffs, nav, actions)
        OutcomeSection(ui, actions, nav)
        Shelf(ui)
        if (ui.demo) DemoTools(ui, actions)
    }
}

@Composable
private fun Header(ui: CounterUi, controls: ListenControls, nav: CounterNav, actions: CounterActions) {
    val spacing = StockbridgeTheme.spacing
    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                ui.shop.name ?: stringResource(R.string.counter_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f).semantics { heading() }
            )
            InfoButton(
                title = stringResource(R.string.counter_info_title),
                points =
                    listOf(
                        stringResource(R.string.counter_guide_step1),
                        stringResource(R.string.counter_guide_step2),
                        stringResource(R.string.counter_guide_step3)
                    )
            )
            IconButton(onClick = nav.openSettings) {
                Icon(painterResource(DsR.drawable.sb_ic_settings), contentDescription = stringResource(R.string.counter_settings))
            }
        }
        if (ui.consentsLoaded) ModeSwitch(ui, actions)
        if (ui.auto) ListenLine(ui.listen, controls, ui.counter.hasSessionContent, actions::clearSession)
    }
}

/** Auto or Manual: M3 segmented buttons that morph squarer on select. Auto needs the microphone consent. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ModeSwitch(ui: CounterUi, actions: CounterActions) {
    val label = stringResource(R.string.mode_switch_label)
    val options = listOf(CounterMode.Auto to R.string.mode_auto, CounterMode.Manual to R.string.mode_manual)
    val current = if (ui.auto) CounterMode.Auto else CounterMode.Manual
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().semantics { contentDescription = label }.testTag("mode-switch")) {
        options.forEachIndexed { i, (mode, text) ->
            SegmentedButton(
                colors = paperSegmentColors(),
                selected = current == mode,
                onClick = { actions.setMode(mode) },
                enabled = mode == CounterMode.Manual || ui.micConsent,
                shape = SegmentedButtonDefaults.itemShape(i, options.size),
                modifier = Modifier.testTag("mode-${mode.name.lowercase()}")
            ) { Text(stringResource(text)) }
        }
    }
}

/** The other mode may suit the shop better today: one line, never a dialog. */
@Composable
private fun HintLine(ui: CounterUi, actions: CounterActions) {
    val hint = ui.hint ?: return
    PaperChit(Modifier.testTag("mode-hint")) {
        Text(
            stringResource(if (hint == ModeHint.TryManual) R.string.hint_try_manual else R.string.hint_try_auto),
            style = MaterialTheme.typography.bodyMedium
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(StockbridgeTheme.spacing.s)) {
            StockbridgeButton(
                stringResource(R.string.hint_switch),
                { actions.setMode(if (hint == ModeHint.TryManual) CounterMode.Manual else CounterMode.Auto) },
                kind = ButtonKind.Tonal
            )
            StockbridgeButton(stringResource(R.string.hint_dismiss), actions::dismissHint, kind = ButtonKind.Text)
        }
    }
}

@Composable
private fun ListenLine(listen: ListenStatus, controls: ListenControls, hasSessionContent: Boolean, onClearSession: () -> Unit) {
    val spacing = StockbridgeTheme.spacing
    val text =
        when (listen) {
            is ListenStatus.Listening -> stringResource(
                if (listen.speaking) R.string.counter_status_hearing else R.string.counter_status_listening
            )

            ListenStatus.Starting -> stringResource(R.string.counter_status_starting)

            ListenStatus.Paused -> stringResource(R.string.counter_status_paused)

            ListenStatus.Off -> stringResource(R.string.counter_status_off)

            is ListenStatus.Stopped -> stringResource(stopText(listen.reason))
        }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.s)) {
        ListeningDot(on = listen is ListenStatus.Listening, speaking = (listen as? ListenStatus.Listening)?.speaking == true)
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f).semantics {
                liveRegion = LiveRegionMode.Polite
            }
        )
    }
    (listen as? ListenStatus.Listening)?.let {
        Text(
            stringResource(
                when {
                    it.fellBack -> R.string.counter_engine_fell_back
                    it.label == EngineLabel.OnDevice -> R.string.counter_engine_on_device
                    it.label == EngineLabel.PhoneService -> R.string.counter_engine_phone_service
                    else -> R.string.counter_engine_sarvam
                }
            ),
            style = MaterialTheme.typography.bodySmall,
            color = StockbridgeTheme.colors.inkSoft
        )
    }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(spacing.s),
        verticalArrangement = Arrangement.spacedBy(spacing.s)
    ) {
        when (listen) {
            is ListenStatus.Listening, ListenStatus.Starting -> {
                StockbridgeButton(stringResource(R.string.counter_pause), controls.pause, kind = ButtonKind.Outlined)
                StockbridgeButton(stringResource(R.string.counter_stop), controls.stop, kind = ButtonKind.Outlined)
            }

            ListenStatus.Paused -> {
                StockbridgeButton(stringResource(R.string.counter_resume), controls.resume, kind = ButtonKind.Tonal)
                StockbridgeButton(stringResource(R.string.counter_stop), controls.stop, kind = ButtonKind.Outlined)
            }

            ListenStatus.Off, is ListenStatus.Stopped -> StockbridgeButton(
                stringResource(R.string.counter_start),
                controls.start,
                kind = ButtonKind.Tonal
            )
        }
        if (hasSessionContent) {
            StockbridgeButton(
                stringResource(R.string.counter_clear_session),
                onClearSession,
                kind = ButtonKind.Outlined,
                modifier = Modifier.testTag("clear-session")
            )
        }
    }
}

/** The red recording dot; it breathes while someone speaks (still under reduced motion). */
@Composable
private fun ListeningDot(on: Boolean, speaking: Boolean) {
    val colors = StockbridgeTheme.colors
    val reduced = rememberReducedMotion()
    val pulse =
        if (speaking && !reduced) {
            rememberInfiniteTransition(label = "dot").animateFloat(
                DOT_DIM,
                1f,
                infiniteRepeatable(tween(DOT_MS), RepeatMode.Reverse),
                label = "dotAlpha"
            ).value
        } else {
            1f
        }
    val color = if (on) colors.munim.copy(alpha = pulse) else colors.inkSoft
    Canvas(Modifier.size(StockbridgeTheme.spacing.m)) {
        drawCircle(color, radius = size.minDimension / 2)
    }
}

@Composable
private fun GateCards(gates: Gates, controls: ListenControls, nav: CounterNav) {
    when {
        gates.consentOff -> GateCard(
            R.string.counter_consent_off_title,
            R.string.counter_consent_off_body,
            R.string.counter_open_settings,
            nav.openSettings
        )

        gates.manual -> GateCard(
            R.string.counter_manual_title,
            R.string.counter_manual_body,
            R.string.counter_open_settings,
            nav.openSettings
        )

        gates.micMissing -> GateCard(
            R.string.counter_allow_mic_title,
            R.string.counter_allow_mic_body,
            R.string.counter_allow,
            controls.allowMic
        )
    }
    if (gates.alertsMissing) {
        GateCard(
            R.string.counter_alerts_title,
            R.string.counter_alerts_body,
            R.string.counter_alerts_turn_on,
            controls.openAlerts
        )
    }
    if (gates.notifyMissing) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.counter_notify_body), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            StockbridgeButton(stringResource(R.string.counter_allow), controls.allowNotify, kind = ButtonKind.Text)
        }
    }
}

@Composable
private fun GateCard(title: Int, body: Int, action: Int, onAction: () -> Unit) {
    PaperChit(Modifier.testTag("gate")) {
        Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(body),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(vertical = StockbridgeTheme.spacing.s)
        )
        StockbridgeButton(stringResource(action), onAction, kind = ButtonKind.Tonal)
    }
}

/** Bills made offline that the server then refused: kept in Bills until the owner has seen them there. */
@Composable
private fun NotSavedCard(count: Int, nav: CounterNav) {
    if (count == 0) return
    PaperChit(Modifier.testTag("not-saved")) {
        Text(
            pluralStringResource(R.plurals.counter_not_saved, count, count),
            style = MaterialTheme.typography.titleMedium
        )
        StockbridgeButton(stringResource(R.string.counter_open_bills), nav.openBills, kind = ButtonKind.Tonal)
    }
}

@Composable
private fun ProblemLine(p: CounterProblem) {
    StatusTag(
        stringResource(
            when (p) {
                CounterProblem.ConsentOff -> R.string.counter_problem_consent
                CounterProblem.SignedOut -> R.string.counter_problem_signed_out
                CounterProblem.NotAllowed -> R.string.counter_problem_not_allowed
                CounterProblem.ServerError -> R.string.counter_problem_server
                CounterProblem.PaymentUsed -> R.string.counter_problem_payment_used
                CounterProblem.AlertUnchecked -> R.string.counter_problem_alert_unchecked
                CounterProblem.LateDropped -> R.string.counter_problem_late_dropped
            }
        ),
        TagTone.Error,
        DsR.drawable.sb_ic_error
    )
}

// ---------------------------------------------------------------- the bill being made now

@Composable
private fun OutcomeSection(ui: CounterUi, actions: CounterActions, nav: CounterNav) {
    val spacing = StockbridgeTheme.spacing
    val s = ui.counter
    // The baskets a sale was answered from, so the PAID stamp lands on the chit the owner tapped.
    val asked = remember { mutableStateMapOf<String, List<Basket>>() }
    val past = s.deckCards
    if (past.isEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.m)) {
            s.payment?.let { PaymentHeader(it) }
            Heard(ui)
            OutcomeBody(ui, s.outcome, asked, actions, nav)
        }
        return
    }

    val totalPages = 1 + past.size
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { totalPages })
    val scope = rememberCoroutineScope()
    LaunchedEffect(s.sale?.id, s.payment?.hash, s.queued?.createdAt) {
        if (pagerState.currentPage != 0) pagerState.animateScrollToPage(0)
    }
    Column(verticalArrangement = Arrangement.spacedBy(spacing.s)) {
        // Payment pill strip: shows current + previous payments at a glance; tap any pill or swipe card below.
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .testTag("bill-deck-pills"),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            DeckPill(
                label = deckPillLabel(s.payment, s.outcome),
                outcome = s.outcome,
                selected = pagerState.currentPage == 0,
                onClick = { scope.launch { pagerState.animateScrollToPage(0) } },
                modifier = Modifier.testTag("deck-pill-0")
            )
            past.forEachIndexed { idx, card ->
                val page = idx + 1
                val cardOutcome = card.outcome
                DeckPill(
                    label = deckPillLabel(card.payment, cardOutcome),
                    outcome = cardOutcome,
                    selected = pagerState.currentPage == page,
                    onClick = { scope.launch { pagerState.animateScrollToPage(page) } },
                    modifier = Modifier.testTag("deck-pill-$page")
                )
            }
        }
        HorizontalPager(
            state = pagerState,
            verticalAlignment = Alignment.Top,
            pageSpacing = spacing.m,
            modifier = Modifier.fillMaxWidth().testTag("bill-deck-pager")
        ) { page ->
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(spacing.m)) {
                if (page == 0) {
                    s.payment?.let { PaymentHeader(it) }
                    Heard(ui)
                    OutcomeBody(ui, s.outcome, asked, actions, nav)
                } else {
                    val card = past[page - 1]
                    card.payment?.let { PaymentHeader(it) }
                    OutcomeBody(ui, card.outcome, asked, actions, nav)
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().testTag("bill-deck-indicator"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            for (i in 0 until totalPages) {
                val active = i == pagerState.currentPage
                Box(
                    Modifier
                        .size(width = if (active) spacing.l else spacing.xs, height = spacing.xs)
                        .clip(CircleShape)
                        .background(if (active) StockbridgeTheme.colors.ink else StockbridgeTheme.colors.rule)
                )
            }
            Spacer(Modifier.size(spacing.xxs))
            Text(
                stringResource(R.string.counter_deck_hint, pagerState.currentPage + 1, totalPages),
                style = MaterialTheme.typography.bodySmall,
                color = StockbridgeTheme.colors.inkSoft
            )
        }
    }
}

@Composable
private fun deckPillLabel(payment: PaymentView?, outcome: Outcome): String {
    val amount = payment?.amountPaise?.let(::formatRupees)
        ?: when (outcome) {
            is Outcome.Saved -> (outcome.sale.paidPaise ?: outcome.sale.totalPaise).toLong().let(::formatRupees)
            is Outcome.Ask -> outcome.sale.paidPaise?.toLong()?.let(::formatRupees)
            is Outcome.Mismatch -> outcome.sale.paidPaise?.toLong()?.let(::formatRupees)
            is Outcome.ConfirmPayment -> formatRupees(outcome.payment.amountPaise)
            is Outcome.Queued -> outcome.sale.amountPaise?.let(::formatRupees)
            else -> null
        }
    val status =
        when (outcome) {
            is Outcome.Saved -> stringResource(R.string.counter_deck_paid)
            is Outcome.Ask -> stringResource(R.string.counter_deck_ask)
            is Outcome.Mismatch -> stringResource(R.string.counter_deck_check)
            is Outcome.WaitingForWords, is Outcome.NothingHeard -> stringResource(R.string.counter_deck_waiting)
            is Outcome.ConfirmPayment -> stringResource(R.string.counter_deck_confirm)
            is Outcome.Queued -> stringResource(R.string.counter_deck_queued)
            Outcome.Listening -> stringResource(R.string.counter_deck_listening)
            Outcome.Idle -> stringResource(R.string.counter_deck_current)
        }
    return if (amount != null) stringResource(R.string.counter_deck_pill_status, amount, status) else status
}

@Composable
private fun DeckPill(label: String, outcome: Outcome, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = StockbridgeTheme.colors
    val spacing = StockbridgeTheme.spacing
    val (bg, fg) =
        when (outcome) {
            is Outcome.Saved -> colors.successContainer to colors.onSuccessContainer

            is Outcome.Ask, is Outcome.WaitingForWords, is Outcome.ConfirmPayment -> colors.warningContainer to colors.onWarningContainer

            is Outcome.Mismatch, is Outcome.NothingHeard ->
                MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer

            else -> colors.card to colors.ink
        }
    Surface(
        onClick = onClick,
        color = bg,
        contentColor = fg,
        shape = StockbridgeShapeTokens.chip,
        border = BorderStroke(
            if (selected) LedgerMargin.hairline * 2 else LedgerMargin.hairline,
            if (selected) colors.ink else colors.rule
        ),
        modifier = modifier.heightIn(min = spacing.touchTarget)
    ) {
        Box(Modifier.padding(horizontal = spacing.m, vertical = spacing.xs), contentAlignment = Alignment.Center) {
            Text(
                label,
                style = MaterialTheme.typography.labelLarge.tabularFigures(),
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

@Composable
private fun OutcomeBody(
    ui: CounterUi,
    outcome: Outcome,
    asked: MutableMap<String, List<Basket>>,
    actions: CounterActions,
    nav: CounterNav
) {
    val spacing = StockbridgeTheme.spacing
    val enter = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val exit = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    AnimatedContent(
        targetState = outcome,
        contentKey = { it::class },
        transitionSpec = {
            (fadeIn(enter) + slideInVertically { it / SLIDE_FRACTION }).togetherWith(fadeOut(exit))
        },
        label = "outcome"
    ) { target ->
        // Only the outcome is a live region, not the words being heard, so TalkBack reads each result once.
        Column(
            verticalArrangement = Arrangement.spacedBy(spacing.m),
            modifier = Modifier.semantics {
                liveRegion = LiveRegionMode.Polite
            }
        ) {
            when (target) {
                Outcome.Idle -> Idle()
                Outcome.Listening -> Listening(ui, actions)
                is Outcome.Saved -> Saved(ui, target.sale, asked[target.sale.id], actions, nav)
                is Outcome.Ask -> Ask(ui, target.sale, target.question, actions) { asked[target.sale.id] = it }
                is Outcome.Mismatch -> Mismatch(ui, target.sale, actions, nav)
                is Outcome.WaitingForWords -> Waiting(target.payment, expired = false, actions, nav)
                is Outcome.NothingHeard -> Waiting(target.payment, expired = true, actions, nav)
                is Outcome.ConfirmPayment -> ConfirmPayment(target.payment, actions)
                is Outcome.Queued -> Queued(target.sale.amountPaise, target.sale.cash, actions)
            }
        }
    }
}

@Composable
private fun PaymentHeader(p: PaymentView) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(StockbridgeTheme.spacing.s)) {
            Text(
                stringResource(R.string.counter_upi_received, clock(p.atMillis)),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            if (p.simulated) SimulatedTag()
        }
        AmountText(p.amountPaise, style = MaterialTheme.typography.displayLarge.tabularFigures().copy(fontWeight = FontWeight.ExtraBold))
    }
}

/** What the phone heard for this customer, and the words being heard now. */
@Composable
private fun Heard(ui: CounterUi) {
    val s = ui.counter
    val last = s.words.lastOrNull()
    if (last == null && s.partial == null) return
    Column(verticalArrangement = Arrangement.spacedBy(StockbridgeTheme.spacing.xs)) {
        last?.let {
            Text(
                stringResource(R.string.counter_heard_at, clock(it.atMillis)),
                style = MaterialTheme.typography.titleSmall,
                color = StockbridgeTheme.colors.inkSoft
            )
            Text(
                stringResource(
                    R.string.counter_quote,
                    s.words.joinToString(" ") { w ->
                        w.text
                    }
                ),
                style = MaterialTheme.typography.titleLarge
            )
        }
        s.partial?.let {
            Text(
                stringResource(R.string.counter_quote, it),
                style = MaterialTheme.typography.titleMedium,
                fontStyle = FontStyle.Italic,
                color = StockbridgeTheme.colors.inkSoft
            )
        }
    }
}

@Composable
private fun Idle() {
    Column(Modifier.testTag("idle-guide")) {
        RedHand(stringResource(R.string.counter_idle))
        Text(
            stringResource(R.string.counter_idle_body),
            style = MaterialTheme.typography.bodyMedium,
            color = StockbridgeTheme.colors.inkSoft
        )
    }
}

/** Items heard with unit price, running total, and +/-/remove controls; a cash close when there is no UPI payment. */
@Composable
private fun Listening(ui: CounterUi, actions: CounterActions) {
    val reducedMotion = rememberReducedMotion()
    val spacing = StockbridgeTheme.spacing
    val colors = StockbridgeTheme.colors
    val lines = ui.counter.counter?.lines.orEmpty()
    var minTotalPaise = 0L
    var maxTotalPaise = 0L
    var allSinglePrice = lines.isNotEmpty()
    for (line in lines) {
        val prices = line.candidates.mapNotNull(actions::priceOf).distinct()
        if (prices.isEmpty()) {
            allSinglePrice = false
        } else {
            minTotalPaise += prices.min() * line.qty
            maxTotalPaise += prices.max() * line.qty
            if (prices.size > 1) allSinglePrice = false
        }
    }

    if (lines.isNotEmpty()) {
        PaperChit(Modifier.testTag("live-bill")) {
            Text(
                stringResource(R.string.counter_live_bill),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                stringResource(R.string.counter_live_bill_hint),
                style = MaterialTheme.typography.bodySmall,
                color = colors.inkSoft
            )
            Spacer(Modifier.height(spacing.s))
            lines.forEachIndexed { idx, line ->
                key(line.id) {
                    // Reduced motion: the line is simply there.
                    val shown = remember { MutableTransitionState(reducedMotion).apply { targetState = true } }
                    AnimatedVisibility(
                        shown,
                        enter =
                            fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()) +
                                expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec())
                    ) {
                        val names = line.candidates.map { label(ui, it) }
                        val itemName =
                            if (names.size == 2) {
                                stringResource(R.string.counter_one_of, names[0], names[1])
                            } else {
                                names.joinToString(" / ")
                            }
                        val prices = line.candidates.mapNotNull(actions::priceOf).distinct().sorted()
                        val unitText =
                            when {
                                prices.size == 1 -> stringResource(R.string.counter_each_price, formatRupees(prices[0]))
                                prices.size > 1 -> prices.joinToString(" / ", transform = ::formatRupees)
                                else -> null
                            }
                        val lineTotalText =
                            when {
                                prices.size == 1 -> formatRupees(prices[0] * line.qty)

                                prices.size > 1 ->
                                    stringResource(
                                        R.string.counter_price_range,
                                        formatRupees(prices.first() * line.qty),
                                        formatRupees(prices.last() * line.qty)
                                    )

                                else -> null
                            }
                        Column(Modifier.fillMaxWidth().padding(vertical = spacing.xs)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                line.candidates.firstOrNull()?.let(::packPhoto)?.let {
                                    Image(painterResource(it), contentDescription = null, modifier = Modifier.size(spacing.xl))
                                    Spacer(Modifier.size(spacing.s))
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(itemName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                    unitText?.let {
                                        Text(it, style = MaterialTheme.typography.bodySmall, color = colors.inkSoft)
                                    }
                                }
                                lineTotalText?.let {
                                    Spacer(Modifier.size(spacing.s))
                                    Text(
                                        it,
                                        style = MaterialTheme.typography.titleMedium.tabularFigures(),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { actions.adjustLineQty(line.id, -1) },
                                    modifier = Modifier.size(spacing.touchTarget).testTag("qty-minus-${line.id}")
                                ) {
                                    Icon(
                                        painterResource(DsR.drawable.sb_ic_remove),
                                        contentDescription = stringResource(R.string.counter_qty_decrease, itemName)
                                    )
                                }
                                Text(
                                    line.qty.toString(),
                                    style = MaterialTheme.typography.titleMedium.tabularFigures(),
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = spacing.xs)
                                )
                                IconButton(
                                    onClick = { actions.adjustLineQty(line.id, +1) },
                                    modifier = Modifier.size(spacing.touchTarget).testTag("qty-plus-${line.id}")
                                ) {
                                    Icon(
                                        painterResource(DsR.drawable.sb_ic_add),
                                        contentDescription = stringResource(R.string.counter_qty_increase, itemName)
                                    )
                                }
                                Spacer(Modifier.weight(1f))
                                StockbridgeButton(
                                    stringResource(R.string.counter_remove),
                                    onClick = { actions.removeLine(line.id) },
                                    kind = ButtonKind.Text,
                                    modifier = Modifier.testTag("remove-line-${line.id}")
                                )
                            }
                        }
                    }
                    if (idx < lines.lastIndex) {
                        HorizontalDivider(thickness = LedgerMargin.hairline, color = colors.rule)
                    }
                }
            }
            if (maxTotalPaise > 0L) {
                HorizontalDivider(thickness = LedgerMargin.hairline, color = colors.ink)
                Spacer(Modifier.height(spacing.s))
                Row(
                    Modifier.fillMaxWidth().testTag("live-total"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(
                            if (allSinglePrice && minTotalPaise == maxTotalPaise) {
                                R.string.counter_live_total
                            } else {
                                R.string.counter_estimated_total
                            }
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    if (allSinglePrice && minTotalPaise == maxTotalPaise) {
                        AmountText(
                            minTotalPaise,
                            style = MaterialTheme.typography.headlineSmall.tabularFigures().copy(fontWeight = FontWeight.ExtraBold)
                        )
                    } else {
                        Text(
                            stringResource(R.string.counter_price_range, formatRupees(minTotalPaise), formatRupees(maxTotalPaise)),
                            style = MaterialTheme.typography.titleLarge.tabularFigures(),
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
    }

    val offlineWords = ui.counter.words.any { it.delivery == com.teamterra.stockbridge.feature.counter.data.Delivery.NotDelivered }
    val exactCashPaise =
        when {
            !offlineWords && allSinglePrice && lines.isNotEmpty() -> minTotalPaise
            !offlineWords -> ui.counter.counter?.cashTotalPaise?.toLong()
            else -> null
        }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(spacing.s),
        verticalArrangement = Arrangement.spacedBy(spacing.s)
    ) {
        if ((exactCashPaise != null && lines.isNotEmpty()) || offlineWords) {
            StockbridgeButton(
                if (exactCashPaise != null) {
                    stringResource(R.string.counter_cash, formatRupees(exactCashPaise))
                } else {
                    stringResource(R.string.counter_cash_unknown)
                },
                actions::closeCash,
                kind = ButtonKind.Outlined,
                confirms = true
            )
        }
        StockbridgeButton(
            stringResource(R.string.counter_clear),
            actions::clearCounter,
            kind = ButtonKind.Outlined,
            modifier = Modifier.testTag("clear-bill")
        )
    }
}

@Composable
private fun Ask(ui: CounterUi, sale: SaleOut, q: Question, actions: CounterActions, remember: (List<Basket>) -> Unit) {
    val spacing = StockbridgeTheme.spacing
    val chosen = ui.counter.chosen?.takeIf { it.saleId == sale.id }
    val paid = q.paidPaise ?: sale.paidPaise?.toLong()
    val drawn = baskets(q, actions::priceOf)
    if (q.kind == Question.Kind.Confirm) {
        RedHand(stringResource(R.string.counter_ask_confirm, formatRupees(paid ?: 0)))
        drawn?.firstOrNull()?.let { b ->
            BasketChit(
                stringResource(R.string.counter_basket, "A"),
                b.lines,
                { label(ui, it) },
                if (chosen !=
                    null
                ) {
                    ChitState.Chosen
                } else {
                    ChitState.Open
                },
                null
            )
        }
        if (q.leftOut.isNotEmpty()) {
            Text(
                stringResource(R.string.counter_left_out, q.leftOut.mapNotNull { it.heard }.joinToString(", ")),
                style = MaterialTheme.typography.bodyMedium,
                color = StockbridgeTheme.colors.inkSoft
            )
        }
        if (chosen == null) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.s)) {
                StockbridgeButton(stringResource(R.string.counter_yes_bill), {
                    actions.choose(Chosen(sale.id, null, null, true, System.currentTimeMillis(), sale.version))
                })
                StockbridgeButton(stringResource(R.string.counter_not_bill), {
                    actions.choose(Chosen(sale.id, null, null, false, System.currentTimeMillis(), sale.version))
                }, kind = ButtonKind.Outlined)
            }
        } else {
            Reopen(actions)
        }
        return
    }
    if (drawn != null) {
        LaunchedEffect(sale.id, drawn) { remember(drawn) }
        SpeakOnce(
            if (drawn.size == 2) {
                stringResource(R.string.counter_ask_two, formatRupees(paid ?: 0))
            } else {
                stringResource(R.string.counter_ask_many, drawn.size, formatRupees(paid ?: 0))
            },
            onSpoken = actions::onSpoken
        )
        RedHand(
            if (drawn.size == 2) {
                stringResource(R.string.counter_ask_two, formatRupees(paid ?: 0))
            } else {
                stringResource(R.string.counter_ask_many, drawn.size, formatRupees(paid ?: 0))
            }
        )
        BasketRow(ui, drawn, chosenItem = chosen?.itemId, paid = false) { b ->
            actions.choose(Chosen(sale.id, q.line, b.answerItemId, null, System.currentTimeMillis(), sale.version))
        }
        if (chosen != null) Reopen(actions)
    } else {
        // The baskets can't be drawn whole (more than one line is unclear): the shared one-tap question for the line.
        OneTapQuestion(
            question = q.heard?.let { stringResource(R.string.counter_ask_pack, it) } ?: stringResource(R.string.counter_ask_pack_unknown),
            options = q.options.map { OneTapOption(it.itemId, label(ui, it.itemId), it.pricePaise) },
            chosen = chosen?.itemId,
            onPick = { id -> actions.choose(Chosen(sale.id, q.line, id, null, System.currentTimeMillis(), sale.version)) },
            onUndo = actions::reopen,
            onSpoken = actions::onSpoken
        )
    }
}

@Composable
private fun BasketRow(ui: CounterUi, drawn: List<Basket>, chosenItem: String?, paid: Boolean, onTap: (Basket) -> Unit) {
    val stacked = LocalDensity.current.fontScale > STACK_FONT_SCALE
    ChitRow(stacked, drawn.size) { i, modifier ->
        val b = drawn[i]
        val state =
            when {
                chosenItem == null -> ChitState.Open
                b.answerItemId == chosenItem -> if (paid) ChitState.Paid else ChitState.Chosen
                else -> ChitState.SetAside
            }
        BasketChit(
            stringResource(R.string.counter_basket, basketLetter(i)),
            b.lines,
            { label(ui, it) },
            state,
            onClick = { onTap(b) },
            modifier = modifier.testTag("basket-$i")
        )
    }
}

/** The tap is held for the undo window (5 s) before it is sent: the seconds left, and Undo. */
@Composable
private fun Reopen(actions: CounterActions, key: Any? = null) {
    Box(Modifier.testTag("reopen")) {
        UndoLine(seconds = (CounterRules.UNDO_MS / MILLIS).toInt(), onUndo = actions::reopen, key = key ?: Unit)
    }
}

/**
 * Payments waiting for their items in Manual (a late alert the owner said yes to, or one held offline that heard
 * nothing). Its own card above the bill: the counter's next bills and questions always show beside it. Manual takes
 * the oldest; Drop gives it up and the owner is told how to add that bill by hand.
 */
@Composable
private fun HandOffCard(waiting: List<ManualPayment.Late>, nav: CounterNav, actions: CounterActions) {
    val p = waiting.firstOrNull() ?: return
    PaperChit(Modifier.testTag("handoff")) {
        Text(
            stringResource(R.string.counter_handoff, formatRupees(p.amountPaise), appName(p.app.wire)),
            style = MaterialTheme.typography.titleMedium
        )
        if (waiting.size > 1) {
            Text(
                pluralStringResource(R.plurals.counter_handoff_more, waiting.size - 1, waiting.size - 1),
                style = MaterialTheme.typography.bodyMedium
            )
        }
        Spacer(Modifier.height(StockbridgeTheme.spacing.s))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(StockbridgeTheme.spacing.s)) {
            StockbridgeButton(stringResource(R.string.counter_handoff_open), {
                actions.pickForManual(p.hash)
                nav.openManual()
            })
            StockbridgeButton(stringResource(R.string.counter_handoff_drop), { actions.dropHandoff(p.hash) }, kind = ButtonKind.Outlined)
        }
    }
}

@Composable
private fun Saved(ui: CounterUi, sale: SaleOut, asked: List<Basket>?, actions: CounterActions, nav: CounterNav) {
    val spacing = StockbridgeTheme.spacing
    val chosen = asked?.firstOrNull { b -> b.answerItemId != null && sale.lines.any { it.itemId == b.answerItemId } }
    if (asked != null && chosen != null) {
        BasketRow(ui, asked, chosenItem = chosen.answerItemId, paid = true) {}
    } else {
        val cash = sale.paymentSource == "cash"
        BasketChit(
            stringResource(R.string.counter_bill),
            sale.lines.map { BasketLine(it.itemId, it.qty, it.unitPricePaise.toLong(), differs = false) },
            { label(ui, it) },
            if (cash) ChitState.Open else ChitState.Paid,
            null,
            totalPaise = sale.totalPaise.toLong()
        )
        if (cash) RubberStamp(stringResource(R.string.counter_stamp_cash), StampTone.Yes, land = true)
    }
    Text(stringResource(R.string.counter_saved_note), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("saved"))
    val stacked = LocalDensity.current.fontScale > STACK_FONT_SCALE
    if (stacked) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(spacing.s)) {
            StockbridgeButton(
                stringResource(R.string.counter_edit_items),
                { nav.openBill(sale.id) },
                kind = ButtonKind.Tonal,
                modifier = Modifier.fillMaxWidth().testTag("edit-saved-bill")
            )
            StockbridgeButton(
                stringResource(R.string.counter_next),
                actions::nextCustomer,
                kind = ButtonKind.Outlined,
                modifier = Modifier.fillMaxWidth()
            )
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(spacing.s)
        ) {
            StockbridgeButton(
                stringResource(R.string.counter_edit_items),
                { nav.openBill(sale.id) },
                kind = ButtonKind.Tonal,
                modifier = Modifier.weight(1f).fillMaxHeight().testTag("edit-saved-bill")
            )
            StockbridgeButton(
                stringResource(R.string.counter_next),
                actions::nextCustomer,
                kind = ButtonKind.Outlined,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
        }
    }
}

@Composable
private fun Mismatch(ui: CounterUi, sale: SaleOut, actions: CounterActions, nav: CounterNav) {
    val spacing = StockbridgeTheme.spacing
    val stacked = LocalDensity.current.fontScale > STACK_FONT_SCALE
    RedHand(
        stringResource(R.string.counter_mismatch_note, formatRupees(sale.totalPaise.toLong()), formatRupees((sale.paidPaise ?: 0).toLong()))
    )
    if (sale.lines.isNotEmpty()) {
        BasketChit(
            stringResource(R.string.counter_bill),
            sale.lines.map { BasketLine(it.itemId, it.qty, it.unitPricePaise.toLong(), differs = false) },
            { label(ui, it) },
            ChitState.Open,
            null,
            totalPaise = sale.totalPaise.toLong()
        )
    }
    RubberStamp(stringResource(R.string.counter_stamp_check), StampTone.Refused)
    Text(stringResource(R.string.counter_mismatch_body), style = MaterialTheme.typography.bodyMedium)
    Column(
        verticalArrangement = Arrangement.spacedBy(spacing.s),
        modifier = Modifier.fillMaxWidth().testTag("mismatch")
    ) {
        // Primary action full-width to match the bill chit; secondary actions sit paired at equal width below.
        StockbridgeButton(
            stringResource(R.string.counter_fix_bill),
            { nav.openBill(sale.id) },
            modifier = Modifier.fillMaxWidth().testTag("fix-bill")
        )
        if (stacked) {
            StockbridgeButton(
                stringResource(R.string.counter_switch_manual),
                actions::switchToManual,
                kind = ButtonKind.Outlined,
                modifier = Modifier.fillMaxWidth()
            )
            StockbridgeButton(
                stringResource(R.string.counter_next),
                actions::nextCustomer,
                kind = ButtonKind.Outlined,
                modifier = Modifier.fillMaxWidth().testTag("mismatch-next")
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(spacing.s)
            ) {
                StockbridgeButton(
                    stringResource(R.string.counter_switch_manual),
                    actions::switchToManual,
                    kind = ButtonKind.Outlined,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                StockbridgeButton(
                    stringResource(R.string.counter_next),
                    actions::nextCustomer,
                    kind = ButtonKind.Outlined,
                    modifier = Modifier.weight(1f).fillMaxHeight().testTag("mismatch-next")
                )
            }
        }
    }
}

@Composable
private fun Waiting(p: PaymentView, expired: Boolean, actions: CounterActions, nav: CounterNav) {
    if (!expired) {
        RedHand(stringResource(R.string.counter_waiting_note, formatRupees(p.amountPaise)))
        RubberStamp(stringResource(R.string.counter_stamp_waiting), StampTone.Waiting)
        Text(stringResource(R.string.counter_waiting_body), style = MaterialTheme.typography.bodyMedium)
    } else {
        RedHand(stringResource(R.string.counter_nothing_heard, formatRupees(p.amountPaise)))
        // A payment held offline has no button here: it comes to the "no items yet" card once its last retry is over,
        // and is saved from there with its alert, never typed in a second time (#80 review).
        if (p.paymentId != null) {
            StockbridgeButton(stringResource(R.string.counter_enter_by_hand), {
                actions.pickForManual(p.hash)
                nav.openManual()
            })
        }
        StockbridgeButton(stringResource(R.string.counter_next), actions::nextCustomer, kind = ButtonKind.Outlined)
    }
}

@Composable
private fun ConfirmPayment(payment: UnverifiedPayment, actions: CounterActions) {
    PaperChit(Modifier.testTag("confirm-payment")) {
        Text(
            stringResource(R.string.counter_confirm_payment, formatRupees(payment.amountPaise), appName(payment.app.wire)),
            style = MaterialTheme.typography.titleLarge
        )
        Text(
            stringResource(R.string.counter_confirm_payment_body),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(vertical = StockbridgeTheme.spacing.s)
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(StockbridgeTheme.spacing.s)) {
            StockbridgeButton(stringResource(R.string.counter_confirm_yes), { actions.answerPayment(true, payment.hash) }, confirms = true)
            StockbridgeButton(stringResource(R.string.counter_not_bill), {
                actions.answerPayment(false, payment.hash)
            }, kind = ButtonKind.Outlined)
        }
    }
}

@Composable
private fun Queued(amount: Long?, cash: Boolean, actions: CounterActions) {
    Row(horizontalArrangement = Arrangement.spacedBy(StockbridgeTheme.spacing.m), verticalAlignment = Alignment.CenterVertically) {
        RubberStamp(stringResource(R.string.counter_stamp_waiting), StampTone.Waiting)
        if (cash || amount == null) RubberStamp(stringResource(R.string.counter_stamp_cash), StampTone.Yes)
    }
    Text(stringResource(R.string.counter_queued), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    Text(stringResource(R.string.counter_queued_body), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("queued"))
    StockbridgeButton(stringResource(R.string.counter_next), actions::nextCustomer, kind = ButtonKind.Outlined)
}

// ---------------------------------------------------------------- the shelf

/** Packs left of the items on this bill; the counts tick down when the bill is saved. */
@Composable
private fun Shelf(ui: CounterUi) {
    val spacing = StockbridgeTheme.spacing
    val ids = shelfItems(ui)
    if (ids.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        Row {
            Text(
                stringResource(R.string.counter_shelf),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f).semantics {
                    heading()
                }
            )
            Text(
                stringResource(R.string.counter_packs_left),
                style = MaterialTheme.typography.bodySmall,
                color = StockbridgeTheme.colors.inkSoft
            )
        }
        HorizontalDivider(thickness = LedgerMargin.hairline, color = StockbridgeTheme.colors.ink)
        ids.forEach { id ->
            Row(Modifier.fillMaxWidth().padding(vertical = spacing.xxs), verticalAlignment = Alignment.CenterVertically) {
                packPhoto(id)?.let {
                    Image(painterResource(it), contentDescription = null, modifier = Modifier.size(spacing.xxl))
                    Spacer(Modifier.size(spacing.m))
                }
                Text(label(ui, id), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                val left = ui.shop.packsLeft[id] ?: 0
                AnimatedContent(
                    left,
                    transitionSpec = { slideInVertically { -it } togetherWith slideOutVertically { it } },
                    label = "packsLeft"
                ) { n ->
                    Text(n.toString(), style = MaterialTheme.typography.headlineSmall.tabularFigures(), fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

private fun shelfItems(ui: CounterUi): List<String> {
    val s = ui.counter
    val fromSale = s.sale?.lines?.map { it.itemId }.orEmpty()
    val fromQuestion = s.sale?.question?.let { com.teamterra.stockbridge.feature.counter.data.parseQuestion(it) }?.let { q ->
        q.lines.flatMap { it.candidates } + q.bill.map { it.itemId }
    }.orEmpty()
    val fromCounter = s.counter?.lines?.flatMap { it.candidates }.orEmpty()
    return (fromSale + fromQuestion + fromCounter).distinct().take(SHELF_ROWS)
}

// ---------------------------------------------------------------- demo

/**
 * Demo mode only, behind the Simulated tag: one of the server's demo lines as a Simulated bill (the server supplies the
 * words, so nothing is captured and no consent is needed), and a Simulated payment alert (task 24c).
 */
@Composable
private fun DemoTools(ui: CounterUi, actions: CounterActions) {
    val spacing = StockbridgeTheme.spacing
    var amount by rememberSaveable { mutableStateOf("") }
    var chosen by rememberSaveable { mutableStateOf<Int?>(null) }
    val suggested = ui.counter.counter?.cashTotalPaise?.let { (it / PAISE).toString() }
    val haptics = LocalHapticFeedback.current
    // Folded by default, so the bill stays the hero on screen; the presenter opens it (task 24c, reviewers' top 10).
    var open by rememberSaveable { mutableStateOf(false) }
    val toggle = stringResource(if (open) R.string.counter_demo_close else R.string.counter_demo_open)
    PaperChit(Modifier.testTag("demo-tools")) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = spacing.touchTarget)
                .clickable(onClickLabel = toggle, role = Role.Button) { open = !open }
                .testTag("demo-toggle"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.s)
        ) {
            Text(stringResource(R.string.counter_demo_title), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            SimulatedTag()
            Icon(
                painterResource(DsR.drawable.sb_ic_chevron_right),
                contentDescription = null,
                modifier = Modifier.graphicsLayer { rotationZ = if (open) QUARTER_TURN else 0f }
            )
        }
        if (!open) return@PaperChit
        Spacer(Modifier.height(spacing.s))
        when (val lines = ui.demoLines) {
            DemoLines.Loading -> LoadingState()

            DemoLines.Failed ->
                ErrorState(
                    stringResource(R.string.counter_demo_lines_error_title),
                    stringResource(R.string.counter_demo_lines_error_body),
                    onRetry = actions::reloadDemoLines
                )

            is DemoLines.Loaded -> {
                // A demo bill is a Simulated UPI bill: only lines with a story amount are offered (the cash line is not).
                val upi = lines.lines.filter { it.paidPaise != null }
                if (upi.isEmpty()) {
                    Text(stringResource(R.string.counter_demo_lines_empty), style = MaterialTheme.typography.bodyMedium)
                } else {
                    Text(stringResource(R.string.counter_demo_pick), style = MaterialTheme.typography.bodyMedium)
                    Column(Modifier.selectableGroup()) {
                        upi.forEach { line ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = spacing.touchTarget)
                                    .selectable(selected = chosen == line.id, role = Role.RadioButton) {
                                        chosen = line.id
                                        amount = line.paidPaise?.let { (it / PAISE).toString() }.orEmpty()
                                    }.testTag("demo-line-${line.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(spacing.s)
                            ) {
                                RadioButton(selected = chosen == line.id, onClick = null)
                                Text(stringResource(R.string.counter_demo_line, line.text), style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }
            }
        }
        OutlinedTextField(
            colors = paperFieldColors(),
            value = amount,
            onValueChange = { amount = it },
            label = { Text(stringResource(R.string.counter_simulate_amount)) },
            placeholder = suggested?.let { { Text(it) } },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("simulate-amount")
        )
        // The chosen server line and the amount make one Simulated bill; it never joins what the mic hears.
        StockbridgeButton(
            stringResource(R.string.counter_send_said),
            {
                chosen?.let { actions.simulateSale(it, amount) }
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                chosen = null
                amount = ""
            },
            kind = ButtonKind.Text,
            enabled = chosen != null && rupeesToPaise(amount) != null,
            modifier = Modifier.testTag("simulate-sale")
        )
        StockbridgeButton(
            stringResource(R.string.counter_simulate),
            {
                actions.simulatePayment(amount.ifEmpty { suggested.orEmpty() })
                amount = ""
            },
            kind = ButtonKind.Tonal,
            enabled = rupeesToPaise(amount.ifEmpty { suggested.orEmpty() }) != null,
            modifier = Modifier.testTag("simulate")
        )
    }
}

// ---------------------------------------------------------------- helpers

/** Basket names come from resources (A, B, C in English; क, ख, ग in Hindi). */
@Composable
private fun basketLetter(i: Int): String {
    val letters = stringResource(R.string.counter_basket_letters).split(' ')
    return letters.getOrElse(i) { (i + 1).toString() }
}

private fun label(ui: CounterUi, itemId: String): String = ui.shop.catalogue[itemId]?.let { "${it.name} ${it.pack}" } ?: itemId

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

private fun stopText(r: StopReason): Int = when (r) {
    StopReason.NoPermission -> R.string.counter_stopped_permission
    StopReason.RecognizerPermission -> R.string.counter_stopped_recognizer_permission
    StopReason.NoConsent -> R.string.counter_stopped_consent
    StopReason.ConsentUnverified -> R.string.counter_stopped_unverified
    StopReason.SignedOut -> R.string.counter_stopped_signed_out
    StopReason.NoRecognizer -> R.string.counter_stopped_no_recognizer
    StopReason.Failing -> R.string.counter_stopped_failing
    StopReason.StartNotAllowed -> R.string.counter_stopped_start
    StopReason.NotAllowedHere -> R.string.counter_stopped_not_here
}

private val clockFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a")

private fun clock(millis: Long): String = clockFormat.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())).lowercase()

private fun Context.has(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

private fun Context.listenerEnabled() = packageName in NotificationManagerCompat.getEnabledListenerPackages(this)

private fun Context.openListenerSettings() {
    val intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                android.content.ComponentName(packageName, "$packageName.alerts.PaymentAlertListener").flattenToString()
            )
        } else {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        }
    runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .onFailure {
            runCatching { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
}

// A new sign-in is not a reopened gate: the next owner taps Start themselves (task 31).
private val RESTARTABLE = setOf(StopReason.NoConsent, StopReason.NoPermission, StopReason.StartNotAllowed)
private const val DOT_DIM = 0.35f
private const val DOT_MS = 700
private const val SLIDE_FRACTION = 8
private const val STACK_FONT_SCALE = 1.3f
private const val SHELF_ROWS = 4
private const val PAISE = 100
private const val QUARTER_TURN = 90f
private const val MILLIS = 1_000L
