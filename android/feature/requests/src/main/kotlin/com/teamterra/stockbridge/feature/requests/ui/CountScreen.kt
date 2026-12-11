package com.teamterra.stockbridge.feature.requests.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.teamterra.stockbridge.core.designsystem.R as DsR
import com.teamterra.stockbridge.core.designsystem.component.ButtonKind
import com.teamterra.stockbridge.core.designsystem.component.EmptyState
import com.teamterra.stockbridge.core.designsystem.component.ErrorState
import com.teamterra.stockbridge.core.designsystem.component.LedgerMargin
import com.teamterra.stockbridge.core.designsystem.component.LoadingState
import com.teamterra.stockbridge.core.designsystem.component.LotCode
import com.teamterra.stockbridge.core.designsystem.component.PaperChit
import com.teamterra.stockbridge.core.designsystem.component.RubberStamp
import com.teamterra.stockbridge.core.designsystem.component.StampTone
import com.teamterra.stockbridge.core.designsystem.component.StatusTag
import com.teamterra.stockbridge.core.designsystem.component.StockbridgeButton
import com.teamterra.stockbridge.core.designsystem.component.TagTone
import com.teamterra.stockbridge.core.designsystem.component.ledgerPaper
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeShapeTokens
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.designsystem.theme.tabularFigures
import com.teamterra.stockbridge.core.model.api.WaitingCount
import com.teamterra.stockbridge.core.network.auth.StoredSession
import com.teamterra.stockbridge.core.network.auth.TokenStore
import com.teamterra.stockbridge.core.network.http.ApiError
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.core.ui.SbTopBar
import com.teamterra.stockbridge.feature.requests.R
import com.teamterra.stockbridge.feature.requests.data.RequestsApi
import com.teamterra.stockbridge.feature.requests.data.RequestsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the owner's tap came to. */
enum class CountAnswer { Confirmed, Refused, Closed, Changed, Offline, Failed }

/** The counts at this shop waiting for the owner (task 26). */
data class CountsUi(
    val loading: Boolean = true,
    val failed: Boolean = false,
    val counts: List<WaitingCount> = emptyList(),
    val busy: Boolean = false,
    val answered: CountAnswer? = null,
    /** Only the shop's owner says yes to stock moving (AGENTS.md §5); the count and its code are the owner's alone. */
    val canAnswer: Boolean = false
)

/**
 * The driver's count at this shop, for the owner's tap (task 26). Read fresh each time with the signed-in login; the
 * answer goes straight to the server (never queued: the driver is waiting at the door, and a late yes would surprise).
 */
@HiltViewModel
class CountsViewModel
@Inject
constructor(private val api: RequestsApi, private val tokens: TokenStore) : ViewModel() {
    private val state = MutableStateFlow(CountsUi())
    val ui: StateFlow<CountsUi> = state.asStateFlow()

    fun load() {
        viewModelScope.launch {
            val session = tokens.current()
            val shop = session?.shopIds?.firstOrNull()
            if (session == null || shop == null || !RequestsRepository.isOwner(session)) {
                state.value = CountsUi(loading = false)
                return@launch
            }
            // A reload with counts on screen keeps them visible (no flash of the loading state).
            state.update { it.copy(loading = it.counts.isEmpty(), failed = false) }
            when (val r = api.waitingCounts(shop)) {
                is ApiResult.Ok ->
                    if (same(session)) {
                        state.update {
                            // A new count since the last answer: the old stamp would read as an answer to it.
                            val answered = it.answered.takeIf { _ -> r.value.items.none { c -> c !in it.counts } }
                            it.copy(loading = false, counts = r.value.items, canAnswer = true, answered = answered)
                        }
                    }

                is ApiResult.Failure -> state.update { it.copy(loading = false, failed = true) }
            }
        }
    }

    fun answer(count: WaitingCount, accept: Boolean) {
        if (state.value.busy) return
        state.update { it.copy(busy = true, answered = null) }
        viewModelScope.launch {
            val out =
                when (val r = api.answerCount(count.stopId, count.submissionId, accept, UUID.randomUUID().toString())) {
                    is ApiResult.Ok -> if (accept) CountAnswer.Confirmed else CountAnswer.Refused

                    is ApiResult.Failure ->
                        when {
                            r.error == ApiError.Offline || r.error == ApiError.Timeout -> CountAnswer.Offline
                            (r.error as? ApiError.Http)?.code in setOf("not_waiting", "stop_closed") -> CountAnswer.Closed
                            (r.error as? ApiError.Http)?.code == "count_changed" -> CountAnswer.Changed
                            else -> CountAnswer.Failed
                        }
                }
            if (out == CountAnswer.Changed) {
                state.update { it.copy(busy = false, answered = out) }
                load()
                return@launch
            }
            state.update {
                it.copy(
                    busy = false,
                    answered = out,
                    counts = if (out == CountAnswer.Offline || out == CountAnswer.Failed) it.counts else it.counts - count
                )
            }
        }
    }

    private suspend fun same(asked: StoredSession) = tokens.current()?.let { it.userId == asked.userId && it.token == asked.token } == true
}

/** The inbox's note that a count is waiting: one tap opens it. Nothing when there is none. */
@Composable
fun CountsBanner(openCounts: () -> Unit, vm: CountsViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    // Read again each time the inbox shows: the count may have been answered, or a new one made, meanwhile.
    LifecycleResumeEffect(vm) {
        vm.load()
        onPauseOrDispose {}
    }
    val first = ui.counts.firstOrNull() ?: return
    val units = first.lines.sumOf { it.countedQty }
    Surface(
        shape = StockbridgeShapeTokens.card,
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        onClick = openCounts,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(StockbridgeTheme.spacing.l), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(DsR.drawable.sb_ic_inventory_2), contentDescription = null)
            Text(
                stringResource(if (first.action == "drop") R.string.count_banner_drop else R.string.count_banner_pick, units),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f).padding(start = StockbridgeTheme.spacing.m)
            )
        }
    }
}

@Composable
fun CountRoute(onBack: () -> Unit, openDocument: (String) -> Unit, vm: CountsViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    LifecycleResumeEffect(vm) {
        vm.load()
        onPauseOrDispose {}
    }
    CountScreen(ui, onBack, openDocument, vm::load, vm::answer)
}

/** One job: say yes (or no) to what the driver counted at this shop. The code is the yes when the owner reads it out. */
@Composable
fun CountScreen(
    ui: CountsUi,
    onBack: () -> Unit,
    openDocument: (String) -> Unit,
    onRetry: () -> Unit,
    onAnswer: (WaitingCount, Boolean) -> Unit
) {
    val spacing = StockbridgeTheme.spacing
    var refuse by rememberSaveable { mutableStateOf<String?>(null) }
    Scaffold(topBar = { SbTopBar(stringResource(R.string.count_title), onBack = onBack) }) { padding ->
        val scroll = rememberScrollState()
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .ledgerPaper(scroll)
                .verticalScroll(scroll)
                .padding(start = LedgerMargin.contentStart, end = spacing.gutter, top = spacing.m, bottom = spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(spacing.m)
        ) {
            ui.answered?.let { Answered(it) }
            when {
                ui.loading -> LoadingState()

                ui.failed -> ErrorState(
                    stringResource(R.string.count_error_title),
                    stringResource(R.string.count_error_body),
                    onRetry = onRetry
                )

                ui.counts.isEmpty() && ui.answered == null ->
                    EmptyState(
                        stringResource(R.string.count_none_title),
                        stringResource(R.string.count_none_body),
                        icon = DsR.drawable.sb_ic_inventory_2
                    )

                else -> ui.counts.forEach { c ->
                    OneCount(c, ui, openDocument, onAnswer = { yes ->
                        if (yes) {
                            onAnswer(c, true)
                        } else {
                            refuse =
                                c.stopId
                        }
                    })
                }
            }
        }
    }
    val asked = ui.counts.firstOrNull { it.stopId == refuse }
    if (asked != null) {
        AlertDialog(
            onDismissRequest = { refuse = null },
            title = { Text(stringResource(R.string.count_refuse_title)) },
            text = { Text(stringResource(R.string.count_refuse_body)) },
            confirmButton = {
                StockbridgeButton(stringResource(R.string.count_refuse_yes), {
                    refuse = null
                    onAnswer(asked, false)
                }, kind = ButtonKind.Text)
            },
            dismissButton = { StockbridgeButton(stringResource(R.string.count_refuse_back), { refuse = null }, kind = ButtonKind.Text) }
        )
    }
}

@Composable
private fun OneCount(c: WaitingCount, ui: CountsUi, openDocument: (String) -> Unit, onAnswer: (Boolean) -> Unit) {
    val spacing = StockbridgeTheme.spacing
    Text(
        stringResource(if (c.action == "drop") R.string.count_heading_drop else R.string.count_heading_pick),
        style = MaterialTheme.typography.headlineSmall,
        modifier = Modifier.semantics { heading() }
    )
    PaperChit {
        c.lines.forEachIndexed { i, l ->
            if (i > 0) HorizontalDivider(color = StockbridgeTheme.colors.rule, modifier = Modifier.padding(vertical = spacing.m))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.l)) {
                Text(l.countedQty.toString(), style = MaterialTheme.typography.displaySmall.tabularFigures())
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    Text(l.name, style = MaterialTheme.typography.titleMedium)
                    l.batchCode?.let { LotCode(stringResource(R.string.count_batch, it)) }
                    if (l.countedQty != l.expectedQty) {
                        Text(
                            stringResource(R.string.count_short, l.expectedQty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = StockbridgeTheme.colors.munim
                        )
                    }
                }
            }
        }
    }
    c.documents.forEach { d ->
        StockbridgeButton(stringResource(R.string.count_open_paper, d.number), { openDocument(d.id) }, kind = ButtonKind.Text)
    }
    if (!ui.canAnswer) return
    // The code, big, for reading out: the driver types it and that is the owner's yes.
    val said = stringResource(R.string.count_code_a11y, c.code.toList().joinToString(" "))
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.count_code_label),
            style = MaterialTheme.typography.bodyMedium,
            color = StockbridgeTheme.colors.inkSoft
        )
        Text(
            c.code,
            style = MaterialTheme.typography.displayMedium.tabularFigures(),
            modifier = Modifier.semantics { contentDescription = said }
        )
    }
    StockbridgeButton(
        stringResource(R.string.count_confirm),
        { onAnswer(true) },
        Modifier.fillMaxWidth().heightIn(min = spacing.touchTarget + spacing.m),
        enabled = !ui.busy,
        confirms = true
    )
    StockbridgeButton(stringResource(R.string.count_not_right), {
        onAnswer(false)
    }, Modifier.fillMaxWidth(), kind = ButtonKind.Outlined, enabled = !ui.busy)
}

@Composable
private fun Answered(a: CountAnswer) {
    when (a) {
        CountAnswer.Confirmed -> {
            RubberStamp(stringResource(R.string.count_stamp_yes), StampTone.Yes, land = true)
            Text(stringResource(R.string.count_confirmed), style = MaterialTheme.typography.titleMedium)
        }

        CountAnswer.Refused -> {
            RubberStamp(stringResource(R.string.count_stamp_no), StampTone.Refused, land = true)
            Text(stringResource(R.string.count_refused), style = MaterialTheme.typography.titleMedium)
        }

        CountAnswer.Changed -> StatusTag(
            stringResource(R.string.count_changed),
            TagTone.Warning,
            DsR.drawable.sb_ic_sync,
            Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        )

        CountAnswer.Closed -> StatusTag(
            stringResource(R.string.count_closed),
            TagTone.Info,
            DsR.drawable.sb_ic_info,
            Modifier.semantics {
                liveRegion =
                    LiveRegionMode.Polite
            }
        )

        CountAnswer.Offline -> StatusTag(
            stringResource(R.string.count_offline),
            TagTone.Warning,
            DsR.drawable.sb_ic_cloud_off,
            Modifier.semantics {
                liveRegion =
                    LiveRegionMode.Polite
            }
        )

        CountAnswer.Failed -> StatusTag(
            stringResource(R.string.count_failed),
            TagTone.Error,
            DsR.drawable.sb_ic_error,
            Modifier.semantics {
                liveRegion =
                    LiveRegionMode.Polite
            }
        )
    }
}
