package com.teamterra.stockbridge.feature.requests.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.teamterra.stockbridge.core.designsystem.R as DsR
import com.teamterra.stockbridge.core.designsystem.component.ButtonKind
import com.teamterra.stockbridge.core.designsystem.component.EmptyState
import com.teamterra.stockbridge.core.designsystem.component.ErrorState
import com.teamterra.stockbridge.core.designsystem.component.FateTag
import com.teamterra.stockbridge.core.designsystem.component.LedgerMargin
import com.teamterra.stockbridge.core.designsystem.component.LoadingState
import com.teamterra.stockbridge.core.designsystem.component.PaperChit
import com.teamterra.stockbridge.core.designsystem.component.SimulatedTag
import com.teamterra.stockbridge.core.designsystem.component.StatusTag
import com.teamterra.stockbridge.core.designsystem.component.StockbridgeButton
import com.teamterra.stockbridge.core.designsystem.component.TagTone
import com.teamterra.stockbridge.core.designsystem.component.ledgerPaper
import com.teamterra.stockbridge.core.designsystem.component.tabContent
import com.teamterra.stockbridge.core.designsystem.theme.PaperMotion
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.ui.SbTopBar
import com.teamterra.stockbridge.feature.counter.ui.packPhoto
import com.teamterra.stockbridge.feature.requests.R
import com.teamterra.stockbridge.feature.requests.data.InboxLoad
import com.teamterra.stockbridge.feature.requests.data.LocalAnswer
import com.teamterra.stockbridge.feature.requests.data.LocalAnswerState
import com.teamterra.stockbridge.feature.requests.data.Offer
import com.teamterra.stockbridge.feature.requests.data.OfferKind
import com.teamterra.stockbridge.feature.requests.data.OfferStatus
import com.teamterra.stockbridge.feature.requests.data.PlanNote
import java.text.DateFormat
import java.util.Date

/** The Requests tab: the agent's waiting offers. One job: see what is asked and open one to answer. */
@Composable
fun InboxRoute(openOffer: (String) -> Unit, openHistory: () -> Unit, openCounts: () -> Unit = {}, vm: InboxViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    InboxScreen(
        ui,
        openOffer,
        openHistory,
        onRetry = vm::refresh,
        onNoteSeen = vm::noteSeen,
        permission = {
            NotificationCard()
            // A count the driver made here waits for the owner's yes (task 26).
            CountsBanner(openCounts)
        }
    )
}

@Composable
fun InboxScreen(
    ui: InboxUi,
    openOffer: (String) -> Unit,
    openHistory: () -> Unit,
    onRetry: () -> Unit,
    onNoteSeen: () -> Unit,
    permission: @Composable () -> Unit = {}
) {
    val spacing = StockbridgeTheme.spacing
    val inbox = ui.inbox
    Scaffold(
        topBar = {
            SbTopBar(stringResource(R.string.requests_title)) {
                IconButton(onClick = openHistory) {
                    Icon(painterResource(DsR.drawable.sb_ic_schedule), contentDescription = stringResource(R.string.requests_recent))
                }
            }
        }
    ) { padding ->
        val list = rememberLazyListState()
        LazyColumn(
            Modifier.padding(padding).fillMaxSize().ledgerPaper(list).tabContent(),
            state = list,
            contentPadding = PaddingValues(start = LedgerMargin.contentStart, end = spacing.gutter, top = spacing.m, bottom = spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(spacing.m)
        ) {
            if (!ui.online) {
                item("offline") {
                    StatusTag(stringResource(R.string.requests_offline), TagTone.Warning, DsR.drawable.sb_ic_cloud_off)
                }
            }
            item("permission") { permission() }
            inbox.note?.let { n -> item("note-${n.at}") { PlanNoteLine(n, onNoteSeen, Modifier.animateItem()) } }
            when {
                inbox.load == InboxLoad.Loading && inbox.offers.isEmpty() -> item("loading") { LoadingState() }

                inbox.load == InboxLoad.Failed && inbox.offers.isEmpty() ->
                    item("error") {
                        ErrorState(
                            stringResource(R.string.requests_error_title),
                            stringResource(R.string.requests_error_body),
                            onRetry = onRetry
                        )
                    }

                inbox.waiting.isEmpty() && inbox.answeredHere.isEmpty() ->
                    item("empty") {
                        val answeredCount = inbox.offers.values.count {
                            it.status == OfferStatus.Accepted || it.status == OfferStatus.Partial || it.status == OfferStatus.Declined
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(spacing.m)) {
                            EmptyState(
                                stringResource(R.string.requests_empty_title),
                                if (answeredCount > 0) {
                                    pluralStringResource(R.plurals.requests_answered_count, answeredCount, answeredCount)
                                } else {
                                    stringResource(R.string.requests_empty_body)
                                }
                            )
                            if (answeredCount > 0) {
                                StockbridgeButton(
                                    stringResource(R.string.requests_view_recent),
                                    openHistory,
                                    kind = ButtonKind.Outlined
                                )
                            }
                        }
                    }
            }
            if (inbox.load == InboxLoad.Failed && inbox.offers.isNotEmpty()) {
                item("stale") {
                    val at = inbox.savedAt?.let { DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(it)) }.orEmpty()
                    ErrorState(
                        stringResource(R.string.requests_error_title),
                        stringResource(R.string.requests_error_saved, at),
                        onRetry = onRetry
                    )
                }
            }
            items(inbox.waiting, key = { it.id }) { o -> OfferCard(o, onClick = { openOffer(o.id) }, modifier = Modifier.animateItem()) }
            if (inbox.answeredHere.isNotEmpty()) {
                item("answered-title") {
                    Text(
                        stringResource(R.string.requests_answered_title),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.animateItem()
                    )
                }
                items(inbox.answeredHere, key = { "done-${it.id}" }) { o ->
                    AnsweredLine(o, inbox.local[o.id], Modifier.animateItem().clickable { openOffer(o.id) })
                }
            }
        }
    }
}

/** One waiting offer: the pack, the verb, the consequence and the expiry with its fate. */
@Composable
fun OfferCard(o: Offer, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val spacing = StockbridgeTheme.spacing
    val open = stringResource(R.string.offer_open, o.item)
    PaperChit(modifier.clickable(onClickLabel = open, role = Role.Button, onClick = onClick)) {
        Row(verticalAlignment = Alignment.Top) {
            o.itemId?.let(::packPhoto)?.let {
                Image(
                    painterResource(it),
                    contentDescription = null,
                    modifier = Modifier.size(spacing.xxxl)
                )
                Spacer(Modifier.width(spacing.m))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                Text(o.item, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(verbLine(o), style = MaterialTheme.typography.bodyLarge)
                Text(consequenceLine(o), style = MaterialTheme.typography.bodyLarge, color = StockbridgeTheme.colors.ink)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.s), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    o.expiryOn?.let {
                        Text(
                            stringResource(R.string.offer_expiry, dayLabel(it)),
                            style = MaterialTheme.typography.bodyMedium,
                            color = StockbridgeTheme.colors.inkSoft
                        )
                    }
                    if (o.kind.isOffer) FateTag(fateOf(o))
                    if (o.simulated) SimulatedTag()
                }
            }
            Icon(painterResource(DsR.drawable.sb_ic_chevron_right), contentDescription = null, tint = StockbridgeTheme.colors.inkSoft)
        }
    }
}

/** An offer answered on this phone: one line with what happened to the answer. */
@Composable
private fun AnsweredLine(o: Offer, local: LocalAnswer?, modifier: Modifier = Modifier) {
    val spacing = StockbridgeTheme.spacing
    val qty = local?.acceptedQty ?: o.acceptedQty ?: 0
    val words =
        when {
            o.kind == OfferKind.Reschedule ->
                stringResource(if (qty == 0) R.string.reschedule_answered_no else R.string.reschedule_answered_yes, o.item)

            qty == 0 -> stringResource(R.string.answered_no, o.item)

            qty < o.qty -> stringResource(R.string.answered_only, qty, o.qty, o.item)

            else -> stringResource(R.string.answered_yes, qty, o.item)
        }
    Column(modifier.fillMaxWidth().padding(vertical = spacing.xs), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        Text(words, style = MaterialTheme.typography.bodyLarge)
        LocalStateTag(local?.state, o.status)
    }
}

@Composable
fun LocalStateTag(state: LocalAnswerState?, status: OfferStatus) {
    val m = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    when {
        state == LocalAnswerState.Changed -> StatusTag(
            stringResource(R.string.local_changed),
            TagTone.Warning,
            DsR.drawable.sb_ic_warning,
            m
        )

        state == LocalAnswerState.Failed -> StatusTag(stringResource(R.string.local_failed), TagTone.Error, DsR.drawable.sb_ic_error, m)

        state == LocalAnswerState.Sent || (state != null && status != OfferStatus.Waiting) ->
            StatusTag(stringResource(R.string.local_sent), TagTone.Success, DsR.drawable.sb_ic_check_circle, m)

        state == LocalAnswerState.Sending -> StatusTag(stringResource(R.string.local_sending), TagTone.Info, DsR.drawable.sb_ic_sync, m)
    }
}

/** "The plan changed": a haldi highlight sweeps the line once and fades; nothing else moves. */
@Composable
private fun PlanNoteLine(n: PlanNote, onSeen: () -> Unit, modifier: Modifier = Modifier) {
    val spacing = StockbridgeTheme.spacing
    val haldi = StockbridgeTheme.colors.haldi
    val sweep = remember(n.at) { Animatable(1f) }
    LaunchedEffect(n.at) { sweep.animateTo(0f, tween(PaperMotion.SWEEP_MS)) }
    val text =
        when (n.kind) {
            PlanNote.Kind.Withdrawn -> stringResource(R.string.note_withdrawn, n.item)
            PlanNote.Kind.Smaller -> stringResource(R.string.note_smaller, n.item, n.qty ?: 0)
            PlanNote.Kind.Expired -> stringResource(R.string.note_expired, n.item)
        }
    Row(
        modifier
            .fillMaxWidth()
            .background(haldi.copy(alpha = NOTE_ALPHA * sweep.value + NOTE_REST_ALPHA), MaterialTheme.shapes.small)
            .padding(spacing.m)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        StockbridgeButton(stringResource(R.string.note_dismiss), onSeen, kind = ButtonKind.Text)
    }
}

private const val NOTE_ALPHA = 0.45f
private const val NOTE_REST_ALPHA = 0.12f

/** Asks for notifications in context, once, on Android 13 and later. After a "no", it offers the settings page. */
@Composable
private fun NotificationCard() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        )
    }
    var dismissed by rememberSaveable { mutableStateOf(false) }
    var refusedOnce by rememberSaveable { mutableStateOf(false) }
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
            granted = ok
            refusedOnce = !ok
        }
    if (granted || dismissed) return
    val spacing = StockbridgeTheme.spacing
    PaperChit {
        Text(stringResource(R.string.notif_card_title), style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(R.string.notif_card_body),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(vertical = spacing.s)
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.s)) {
            if (refusedOnce) {
                StockbridgeButton(stringResource(R.string.notif_card_settings), {
                    context.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }, kind = ButtonKind.Tonal)
            } else {
                StockbridgeButton(stringResource(R.string.notif_card_allow), {
                    launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }, kind = ButtonKind.Tonal)
            }
            StockbridgeButton(stringResource(R.string.notif_card_later), { dismissed = true }, kind = ButtonKind.Text)
        }
    }
}
