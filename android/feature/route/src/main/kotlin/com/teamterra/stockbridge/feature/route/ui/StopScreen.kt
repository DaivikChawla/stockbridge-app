package com.teamterra.stockbridge.feature.route.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.teamterra.stockbridge.core.designsystem.R as DsR
import com.teamterra.stockbridge.core.designsystem.component.ButtonKind
import com.teamterra.stockbridge.core.designsystem.component.EmptyState
import com.teamterra.stockbridge.core.designsystem.component.LedgerMargin
import com.teamterra.stockbridge.core.designsystem.component.LoadingState
import com.teamterra.stockbridge.core.designsystem.component.LotCode
import com.teamterra.stockbridge.core.designsystem.component.PaperChit
import com.teamterra.stockbridge.core.designsystem.component.StockbridgeButton
import com.teamterra.stockbridge.core.designsystem.component.ledgerPaper
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.designsystem.theme.tabularFigures
import com.teamterra.stockbridge.core.ui.SbTopBar
import com.teamterra.stockbridge.feature.route.R
import com.teamterra.stockbridge.feature.route.data.HandOver
import com.teamterra.stockbridge.feature.route.data.RouteLoad
import com.teamterra.stockbridge.feature.route.data.StopAction
import com.teamterra.stockbridge.feature.route.data.StopChange
import com.teamterra.stockbridge.feature.route.data.StopProgress
import com.teamterra.stockbridge.feature.route.data.Visit
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * One stop (tasks 25 and 26): its one job is the hand-over. Count each line, tick the batch and the papers, send the
 * count; then the owner taps Confirm on their phone, or reads out a code the driver types. The screen follows its
 * **leg** (action and moves) through re-plans, so a split or merge never shows another shop's leg; if the leg left
 * the route, it says so.
 */
@Composable
fun StopScreen(visitKey: String, onBack: () -> Unit, vm: RouteViewModel = hiltViewModel(), hand: HandOverViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val handUi by hand.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val day = ui.route.day
    // The leg this screen was opened on, kept across re-plans (a rebuild gives the stop a new id and maybe a new key).
    var leg by rememberSaveable(visitKey) { mutableStateOf<List<String>?>(null) }
    val first = day?.visit(visitKey)
    LaunchedEffect(first != null) {
        if (leg == null && first != null) leg = listOf(first.action.name) + first.moveIds.sorted()
    }
    val visit = leg?.let { l -> day?.follow(StopAction.valueOf(l.first()), l.drop(1).toSet()) } ?: first.takeIf { leg == null }
    LaunchedEffect(visit?.moveIds) { visit?.let { hand.onLeg(it.moveIds) } }
    val noApp = stringResource(R.string.rt_no_maps_app, visit?.address.orEmpty())
    StopContent(
        ui = ui,
        visit = visit,
        hand = handUi,
        actions = hand,
        onBack = onBack,
        onNavigate = { navigateTo(context, it, noApp) },
        onRetry = vm::retry,
        onSend = hand::send,
        onCode = hand::sendCode,
        onFail = hand::fail,
        onCountAgain = hand::countAgain
    )
}

@Composable
fun StopContent(
    ui: RouteUi,
    visit: Visit?,
    hand: HandOverUi,
    actions: HandOverActions,
    onBack: () -> Unit,
    onNavigate: (Visit) -> Unit,
    onRetry: () -> Unit,
    onSend: (Visit) -> Unit = {},
    onCode: (Visit) -> Unit = {},
    onFail: (Visit, FailReason) -> Unit = { _, _ -> },
    onCountAgain: () -> Unit = {}
) {
    val spacing = StockbridgeTheme.spacing
    var problem by rememberSaveable { mutableStateOf(false) }
    // The stamp lands only when the stop is confirmed while this screen is open, not when a done stop is reopened.
    val openedOpen = remember(visit?.stopId == null) { visit?.progress != StopProgress.Done }
    // Held while the route is being replaced: these counts may already be wrong.
    val enabled = ui.route.actionable && !hand.busy
    val phase = visit?.let { phaseOf(it, hand, queued = it.stopId in ui.queuedStops) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { SbTopBar(visit?.let { stringResource(R.string.rt_stop_title, it.number) } ?: "", onBack = onBack) },
        bottomBar = {
            if (visit != null && phase != null) {
                val mod =
                    Modifier.navigationBarsPadding().padding(
                        start = LedgerMargin.contentStart,
                        end = spacing.gutter,
                        bottom = spacing.l
                    ).fillMaxWidth().heightIn(min = MAIN_BUTTON)
                when (phase) {
                    StopPhase.Count ->
                        Column(
                            Modifier
                                .navigationBarsPadding()
                                .padding(start = LedgerMargin.contentStart, end = spacing.gutter, bottom = spacing.l),
                            verticalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            if (!hand.batchChecked) {
                                Text(
                                    stringResource(R.string.rt_send_count_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StockbridgeTheme.colors.inkSoft
                                )
                            }
                            StockbridgeButton(
                                stringResource(R.string.rt_send_count),
                                { onSend(visit) },
                                Modifier.fillMaxWidth().heightIn(min = MAIN_BUTTON),
                                enabled = enabled && hand.batchChecked,
                                confirms = true
                            )
                        }

                    StopPhase.Waiting ->
                        StockbridgeButton(
                            stringResource(R.string.rt_confirm_code),
                            { onCode(visit) },
                            mod,
                            enabled = enabled && hand.codeReady,
                            confirms = true
                        )

                    StopPhase.Queued, StopPhase.Over ->
                        StockbridgeButton(stringResource(R.string.rt_back_to_route), onBack, mod, kind = ButtonKind.Tonal)
                }
            }
        }
    ) { padding ->
        val scroll = rememberScrollState()
        Column(
            Modifier
                .fillMaxSize()
                .ledgerPaper(scroll)
                .padding(padding)
                .verticalScroll(scroll)
                .padding(start = LedgerMargin.contentStart, end = spacing.gutter, top = spacing.s, bottom = spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(spacing.m)
        ) {
            when {
                visit != null && phase != null -> {
                    StaleSlip(ui.route.freshness, onRetry.takeUnless { ui.refreshing })
                    StopHeader(visit, onNavigate.takeIf { phase != StopPhase.Over && ui.route.actionable })
                    when (phase) {
                        StopPhase.Count -> CountForm(visit, hand, enabled, actions)
                        StopPhase.Queued -> QueuedCount(visit)
                        StopPhase.Waiting -> WaitingForOwner(visit, hand, enabled, actions)
                        StopPhase.Over -> StopOutcome(visit, land = openedOpen)
                    }
                    hand.result?.let { HandOverResult(it) }
                    if (phase == StopPhase.Waiting) {
                        StockbridgeButton(stringResource(R.string.rt_count_again), onCountAgain, kind = ButtonKind.Text, enabled = enabled)
                    }
                    if (phase == StopPhase.Count || phase == StopPhase.Waiting) {
                        StockbridgeButton(
                            stringResource(R.string.rt_problem),
                            { problem = true },
                            kind = ButtonKind.Outlined,
                            enabled = enabled
                        )
                    }
                    if (phase == StopPhase.Over) StopBody(visit)
                }

                ui.route.load == RouteLoad.Loading -> LoadingState()

                else -> {
                    EmptyState(
                        stringResource(R.string.rt_stop_gone_title),
                        stringResource(R.string.rt_stop_gone_body),
                        icon = DsR.drawable.sb_ic_info
                    )
                    StockbridgeButton(stringResource(R.string.rt_back_to_route), onBack, Modifier.fillMaxWidth())
                }
            }
        }
    }
    if (problem && visit != null) {
        ProblemDialog(
            onPick = {
                problem = false
                onFail(visit, it)
            },
            onDismiss = { problem = false }
        )
    }
}

/** Where the hand-over stands at this stop. */
enum class StopPhase { Count, Queued, Waiting, Over }

fun phaseOf(visit: Visit, hand: HandOverUi, queued: Boolean = false): StopPhase = when {
    visit.progress == StopProgress.Done || visit.progress == StopProgress.Skipped || visit.progress == StopProgress.Retry -> StopPhase.Over

    visit.awaitingOwner && !hand.recount -> StopPhase.Waiting

    // Saved on this phone, not sent: the owner has no code yet, and a second count would only replace it.
    queued || hand.result == HandOver.Saved -> StopPhase.Queued

    else -> StopPhase.Count
}

@Composable
private fun StopHeader(visit: Visit, onNavigate: ((Visit) -> Unit)?) {
    val spacing = StockbridgeTheme.spacing
    Column {
        Text(visit.shopName, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
        Text(visit.address, style = MaterialTheme.typography.bodyLarge, color = StockbridgeTheme.colors.inkSoft)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(spacing.s), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(actionIcon(visit.action)), contentDescription = null, modifier = Modifier.size(spacing.xl))
        Text(
            stringResource(if (visit.action == StopAction.PickUp) R.string.rt_pick_up_here else R.string.rt_drop_here),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f).semantics { heading() }
        )
        VisitTag(visit)
    }
    if (onNavigate != null) {
        StockbridgeButton(stringResource(R.string.rt_navigate), { onNavigate(visit) }, kind = ButtonKind.Outlined)
    }
}

@Composable
private fun StopBody(visit: Visit) {
    val spacing = StockbridgeTheme.spacing
    PaperChit {
        visit.items.forEachIndexed { i, item ->
            if (i > 0) HorizontalDivider(color = StockbridgeTheme.colors.rule, modifier = Modifier.padding(vertical = spacing.m))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.l)) {
                Column(horizontalAlignment = Alignment.End, modifier = Modifier.heightIn(min = spacing.touchTarget)) {
                    val change = (visit.change as? StopChange.Count)?.takeIf { visit.items.size == 1 }
                    if (change != null) {
                        val was = stringResource(R.string.rt_was, change.before)
                        Text(
                            change.before.toString(),
                            style = MaterialTheme.typography.titleMedium.tabularFigures().copy(textDecoration = TextDecoration.LineThrough),
                            color = StockbridgeTheme.colors.munim,
                            modifier = Modifier.semantics { contentDescription = was }
                        )
                    }
                    Text((item.counted ?: item.qty).toString(), style = MaterialTheme.typography.displaySmall.tabularFigures())
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    Text(formatUnits(item.name), style = MaterialTheme.typography.titleMedium)
                    item.batchCode?.let { LotCode(stringResource(R.string.rt_batch, it)) }
                    item.expiryOn?.let {
                        Text(
                            stringResource(R.string.rt_use_by, shortDate(it)),
                            style = MaterialTheme.typography.bodyMedium,
                            color = StockbridgeTheme.colors.inkSoft
                        )
                    }
                }
            }
        }
    }
    Text(
        stringResource(R.string.rt_papers_title),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.semantics {
            heading()
        }
    )
    if (visit.papers.isEmpty()) {
        Text(stringResource(R.string.rt_papers_none), style = MaterialTheme.typography.bodyMedium, color = StockbridgeTheme.colors.inkSoft)
    } else {
        PaperChit {
            visit.papers.forEachIndexed { i, p ->
                if (i > 0) HorizontalDivider(color = StockbridgeTheme.colors.rule, modifier = Modifier.padding(vertical = spacing.s))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.m),
                    modifier = Modifier.heightIn(min = spacing.touchTarget)
                ) {
                    Icon(painterResource(DsR.drawable.sb_ic_description), contentDescription = null)
                    Column(Modifier.weight(1f)) {
                        Text(paperText(p), style = MaterialTheme.typography.titleSmall)
                        Text(
                            stringResource(if (p.handedOver) R.string.rt_paper_handed else R.string.rt_draft_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = StockbridgeTheme.colors.inkSoft
                        )
                    }
                }
            }
        }
    }
}

private fun shortDate(iso: String): String =
    runCatching { LocalDate.parse(iso).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)) }.getOrDefault(iso)
