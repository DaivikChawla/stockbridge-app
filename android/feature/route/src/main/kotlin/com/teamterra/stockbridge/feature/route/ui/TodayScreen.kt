package com.teamterra.stockbridge.feature.route.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.teamterra.stockbridge.core.designsystem.R as DsR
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
import com.teamterra.stockbridge.core.designsystem.component.ledgerPaper
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.designsystem.theme.tabularFigures
import com.teamterra.stockbridge.core.ui.ConnectionStatus
import com.teamterra.stockbridge.core.ui.InfoButton
import com.teamterra.stockbridge.feature.route.R
import com.teamterra.stockbridge.feature.route.data.RouteDay
import com.teamterra.stockbridge.feature.route.data.RouteLoad
import com.teamterra.stockbridge.feature.route.data.StopProgress
import java.text.DateFormat
import java.util.Date

/**
 * Today (design v2 delivery board): the route and its day, what the van carries, the stops in order, and one
 * filled button at the bottom for the thumb. [menu] is the overflow (Day end, Settings).
 */
@Composable
fun TodayScreen(onStart: () -> Unit, onOpenStop: (String) -> Unit, menu: @Composable () -> Unit, vm: RouteViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    TodayContent(ui, onStart, onOpenStop, vm::retry, vm::changeSeen, menu)
}

@Composable
fun TodayContent(
    ui: RouteUi,
    onStart: () -> Unit,
    onOpenStop: (String) -> Unit,
    onRetry: () -> Unit,
    onChangeSeen: () -> Unit,
    menu: @Composable () -> Unit
) {
    val spacing = StockbridgeTheme.spacing
    val day = ui.route.day
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (day != null && day.visits.isNotEmpty()) {
                val current = day.current
                Column(
                    Modifier.navigationBarsPadding().padding(start = LedgerMargin.contentStart, end = spacing.gutter, bottom = spacing.l)
                ) {
                    StockbridgeButton(
                        text = when {
                            current == null -> stringResource(R.string.rt_see_map)
                            day.summary.done == 0 -> stringResource(R.string.rt_start)
                            else -> stringResource(R.string.rt_go_to, current.number)
                        },
                        onClick = onStart,
                        modifier = Modifier.fillMaxWidth().heightIn(min = MAIN_BUTTON),
                        enabled = ui.route.actionable
                    )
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
                .padding(start = LedgerMargin.contentStart, end = spacing.gutter, top = spacing.l, bottom = spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(spacing.m)
        ) {
            Header(day, menu)
            // No "Synthetic route" chip (ADR-042): the sign-in demo note and About say it once.
            ConnectionStatus(ui.stream, ui.online)
            Body(ui, day, onOpenStop, onRetry, onChangeSeen)
        }
    }
}

@Composable
private fun Header(day: RouteDay?, menu: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            if (day != null) {
                Text(
                    routeTitle(day.routeName, day.runOn),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.semantics {
                        heading()
                    }
                )
                Text(
                    routeSubtitle(day.routeName, day.runOn),
                    style = MaterialTheme.typography.bodyLarge,
                    color = StockbridgeTheme.colors.inkSoft
                )
            } else {
                Text(
                    stringResource(R.string.rt_map_title),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.semantics {
                        heading()
                    }
                )
            }
        }
        InfoButton(
            title = stringResource(R.string.rt_info_title),
            points =
                listOf(
                    stringResource(R.string.rt_info_1),
                    stringResource(R.string.rt_info_2),
                    stringResource(R.string.rt_info_3)
                )
        )
        menu()
    }
}

@Composable
private fun ColumnScope.Body(ui: RouteUi, day: RouteDay?, onOpenStop: (String) -> Unit, onRetry: () -> Unit, onChangeSeen: () -> Unit) {
    val spacing = StockbridgeTheme.spacing
    val route = ui.route
    when {
        day == null && route.load == RouteLoad.Loading -> LoadingState()

        day == null && route.load == RouteLoad.Failed ->
            ErrorState(
                stringResource(R.string.rt_load_failed_title),
                stringResource(R.string.rt_load_failed_body),
                onRetry = onRetry.takeUnless {
                    ui.refreshing
                }
            )

        day == null -> {
            // A route.updated whose read failed: say so here too, with Try again, not just "no route yet".
            StaleSlip(route.freshness, onRetry.takeUnless { ui.refreshing })
            EmptyState(
                stringResource(R.string.rt_no_plan_title),
                stringResource(R.string.rt_no_plan_body),
                icon = DsR.drawable.sb_ic_inventory_2
            )
        }

        day.visits.isEmpty() -> EmptyState(
            stringResource(R.string.rt_no_stops_title),
            stringResource(R.string.rt_no_stops_body),
            icon = DsR.drawable.sb_ic_inventory_2
        )

        else -> {
            StaleSlip(route.freshness, onRetry.takeUnless { ui.refreshing })
            route.newVersion?.let { ChangedSlip(it, day.changedCount, onChangeSeen, notes = route.replanNotes) }
            if (day.finished) DayEnd(day, ui.outboxWaiting, ui.outboxFailed) else Summary(day)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    stringResource(R.string.rt_stops_in_order),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f).semantics {
                        heading()
                    }
                )
                Text(
                    stringResource(R.string.rt_progress, day.summary.done, day.summary.stops),
                    style = MaterialTheme.typography.bodyMedium.tabularFigures(),
                    color = StockbridgeTheme.colors.inkSoft
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface)
            val focus = day.current?.key
            day.visits.forEach { v -> VisitRow(v, highlighted = v.key == focus, onClick = { onOpenStop(v.key) }) }
            if (route.fromCache && route.savedAt != null) {
                Text(
                    stringResource(R.string.rt_saved_at, DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(route.savedAt))),
                    style = MaterialTheme.typography.bodySmall,
                    color = StockbridgeTheme.colors.inkSoft
                )
            }
            Spacer(Modifier.padding(bottom = spacing.l))
        }
    }
}

/** What the van does today: stops, pick-ups and drops, units each way, papers to hand over. */
@Composable
private fun Summary(day: RouteDay) {
    val spacing = StockbridgeTheme.spacing
    val s = day.summary
    PaperChit {
        Text(
            joinWords(
                listOf(
                    pluralStringResource(R.plurals.rt_stops, s.stops, s.stops),
                    pluralStringResource(R.plurals.rt_pickups, s.pickUps, s.pickUps),
                    pluralStringResource(R.plurals.rt_drops, s.drops, s.drops)
                )
            ),
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(Modifier.padding(top = spacing.s))
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.l)) {
            Figure(stringResource(R.string.rt_units_pick), s.unitsToPick, Modifier.weight(1f))
            Figure(stringResource(R.string.rt_units_drop), s.unitsToDrop, Modifier.weight(1f))
            Figure(stringResource(R.string.rt_papers), s.papers, Modifier.weight(1f))
        }
    }
}

/** The day is over for the van: what was done, what waits for the owners, and whether everything reached the server. */
@Composable
private fun DayEnd(day: RouteDay, waiting: Int, failed: Int) {
    val spacing = StockbridgeTheme.spacing
    val done = day.visits.count { it.progress == StopProgress.Done }
    val retry = day.visits.count { it.progress == StopProgress.Retry }
    val papers = day.visits.flatMap { v -> v.papers.filter { it.handedOver }.map { it.id } }.toSet().size
    PaperChit {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.s)) {
            RubberStamp(stringResource(R.string.rt_day_end_title), if (retry == 0) StampTone.Yes else StampTone.Waiting)
            Text(stringResource(R.string.rt_day_end_done, done), style = MaterialTheme.typography.titleMedium)
            if (retry > 0) Text(stringResource(R.string.rt_day_end_retry, retry), style = MaterialTheme.typography.bodyLarge)
            Text(stringResource(R.string.rt_day_end_papers, papers), style = MaterialTheme.typography.bodyLarge)
            when {
                failed > 0 -> StatusTag(stringResource(R.string.rt_day_end_failed, failed), TagTone.Error, DsR.drawable.sb_ic_error)

                waiting > 0 -> StatusTag(
                    stringResource(R.string.rt_day_end_waiting, waiting),
                    TagTone.Warning,
                    DsR.drawable.sb_ic_cloud_off
                )

                else -> StatusTag(stringResource(R.string.rt_day_end_synced), TagTone.Success, DsR.drawable.sb_ic_check_circle)
            }
        }
    }
}

@Composable
private fun Figure(label: String, value: Int, modifier: Modifier) {
    Column(modifier) {
        Text(value.toString(), style = MaterialTheme.typography.headlineLarge.tabularFigures())
        Text(label, style = MaterialTheme.typography.bodySmall, color = StockbridgeTheme.colors.inkSoft)
    }
}

internal val MAIN_BUTTON = 64.dp
