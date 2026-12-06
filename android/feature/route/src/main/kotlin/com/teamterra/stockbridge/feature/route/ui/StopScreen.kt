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
import androidx.compose.runtime.getValue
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
import com.teamterra.stockbridge.feature.route.data.RouteLoad
import com.teamterra.stockbridge.feature.route.data.StopAction
import com.teamterra.stockbridge.feature.route.data.StopChange
import com.teamterra.stockbridge.feature.route.data.Visit
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * One stop, read-only (task 25): what to pick up or drop, each count large with its batch, and the papers to hand
 * over. Known by its visit key, so it stays open through a re-plan; if the visit left the route, it says so.
 */
@Composable
fun StopScreen(visitKey: String, onBack: () -> Unit, vm: RouteViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val visit = ui.route.day?.visit(visitKey)
    val noApp = stringResource(R.string.rt_no_maps_app, visit?.address.orEmpty())
    StopContent(ui, visitKey, onBack, onNavigate = { navigateTo(context, it, noApp) }, onRetry = vm::retry)
}

@Composable
fun StopContent(ui: RouteUi, visitKey: String, onBack: () -> Unit, onNavigate: (Visit) -> Unit, onRetry: () -> Unit) {
    val spacing = StockbridgeTheme.spacing
    val visit = ui.route.day?.visit(visitKey)
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { SbTopBar(visit?.let { stringResource(R.string.rt_stop_title, it.number) } ?: "", onBack = onBack) },
        bottomBar = {
            if (visit != null) {
                StockbridgeButton(
                    stringResource(R.string.rt_navigate),
                    { onNavigate(visit) },
                    Modifier.navigationBarsPadding().padding(
                        start = LedgerMargin.contentStart,
                        end = spacing.gutter,
                        bottom = spacing.l
                    ).fillMaxWidth().heightIn(min = MAIN_BUTTON),
                    // Held while the route is being replaced: these counts may already be wrong.
                    enabled = ui.route.actionable
                )
            }
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .ledgerPaper()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(start = LedgerMargin.contentStart, end = spacing.gutter, top = spacing.s, bottom = spacing.xl),
            verticalArrangement = Arrangement.spacedBy(spacing.m)
        ) {
            when {
                visit != null -> {
                    StaleSlip(ui.route.freshness, onRetry.takeUnless { ui.refreshing })
                    StopBody(visit)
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
}

@Composable
private fun StopBody(visit: Visit) {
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
                    Text(item.qty.toString(), style = MaterialTheme.typography.displaySmall.tabularFigures())
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    Text(item.name, style = MaterialTheme.typography.titleMedium)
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
                            stringResource(R.string.rt_draft_note),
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
