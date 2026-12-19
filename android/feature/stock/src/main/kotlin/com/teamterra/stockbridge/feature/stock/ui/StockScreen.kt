package com.teamterra.stockbridge.feature.stock.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.teamterra.stockbridge.core.designsystem.R as DsR
import com.teamterra.stockbridge.core.designsystem.component.ButtonKind
import com.teamterra.stockbridge.core.designsystem.component.EmptyState
import com.teamterra.stockbridge.core.designsystem.component.ErrorState
import com.teamterra.stockbridge.core.designsystem.component.Fate
import com.teamterra.stockbridge.core.designsystem.component.FateTag
import com.teamterra.stockbridge.core.designsystem.component.LedgerMargin
import com.teamterra.stockbridge.core.designsystem.component.LoadingState
import com.teamterra.stockbridge.core.designsystem.component.PaperChit
import com.teamterra.stockbridge.core.designsystem.component.StockbridgeButton
import com.teamterra.stockbridge.core.designsystem.component.ledgerPaper
import com.teamterra.stockbridge.core.designsystem.component.paperSegmentColors
import com.teamterra.stockbridge.core.designsystem.component.tabContent
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeShapeTokens
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.designsystem.theme.tabularFigures
import com.teamterra.stockbridge.core.model.api.StockItemOut
import com.teamterra.stockbridge.feature.counter.ui.packPhoto
import com.teamterra.stockbridge.feature.stock.R
import com.teamterra.stockbridge.feature.stock.data.StockFilter
import com.teamterra.stockbridge.feature.stock.data.StockLoad
import com.teamterra.stockbridge.feature.stock.data.StockRules
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The Stock tab (task 23, board shop-stock): the shelf most urgent first, one "needs you" card, filters. */
@Composable
fun StockRoute(
    openItem: (String) -> Unit,
    openOffer: (String) -> Unit,
    openCheck: () -> Unit,
    openIntake: () -> Unit,
    vm: StockViewModel = hiltViewModel(),
    intake: StockIntakeViewModel = hiltViewModel()
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val canReceive by intake.available.collectAsStateWithLifecycle()
    // Each time the tab is shown or the app comes back, read the shelf again: the saved copy is only for start-up.
    LifecycleResumeEffect(Unit) {
        vm.refresh()
        onPauseOrDispose { }
    }
    StockContent(ui, vm::setFilter, vm::refresh, openItem, openOffer, openCheck, openIntake.takeIf { canReceive })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockContent(
    ui: StockUi,
    onFilter: (StockFilter) -> Unit,
    onRetry: () -> Unit,
    openItem: (String) -> Unit,
    openOffer: (String) -> Unit,
    openCheck: () -> Unit,
    openIntake: (() -> Unit)? = null
) {
    val spacing = StockbridgeTheme.spacing
    val stock = ui.state.stock
    Column(Modifier.fillMaxSize().ledgerPaper().statusBarsPadding()) {
        Header(ui, openCheck, openIntake)
        when {
            stock == null && ui.state.load == StockLoad.Failed ->
                ErrorState(
                    stringResource(R.string.stock_failed_title),
                    stringResource(R.string.stock_failed_body),
                    Modifier.padding(spacing.gutter),
                    onRetry
                )

            stock == null -> LoadingState(Modifier.padding(spacing.gutter))

            stock.items.isEmpty() ->
                EmptyState(
                    stringResource(R.string.stock_empty_title),
                    stringResource(R.string.stock_empty_body),
                    Modifier.padding(spacing.gutter),
                    DsR.drawable.sb_ic_inventory_2
                )

            // The header stays; the list scrolls on a sheet of its own, so its lines move with the rows.
            else -> {
                val list = rememberLazyListState()
                // Pull down to read the shelf again (the same read as Retry).
                PullToRefreshBox(ui.refreshing, onRetry, Modifier.fillMaxSize().testTag(STOCK_LIST_TAG)) {
                    LazyColumn(Modifier.fillMaxSize().ledgerPaper(list).tabContent(), state = list) {
                        if (ui.state.stale) item { SavedCopy(ui.state.savedAt, onRetry) }
                        ui.needsYou?.let { n -> item { NeedsYou(n, ui.waitingGiveCount, openOffer) } }
                        item { Filters(ui.filter, onFilter) }
                        item { ListHeader() }
                        val rows = ui.items
                        if (rows.isEmpty()) {
                            item {
                                Text(
                                    stringResource(
                                        if (ui.filter ==
                                            StockFilter.Low
                                        ) {
                                            R.string.stock_empty_filter_low
                                        } else {
                                            R.string.stock_empty_filter_expiring
                                        }
                                    ),
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.padding(start = LedgerMargin.contentStart, end = spacing.gutter, top = spacing.l)
                                )
                            }
                        }
                        // No "Synthetic sales" chip here (ADR-042): onboarding and About say once that the data is demo data.
                        items(rows, key = { it.itemId }) { StockRow(it, openItem, Modifier.animateItem()) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(ui: StockUi, openCheck: () -> Unit, openIntake: (() -> Unit)?) {
    val spacing = StockbridgeTheme.spacing
    Row(
        Modifier.fillMaxWidth().padding(start = LedgerMargin.contentStart, end = spacing.s, top = spacing.l, bottom = spacing.s),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                ui.who.shopName ?: stringResource(R.string.stock_title),
                style = MaterialTheme.typography.headlineSmallEmphasized,
                modifier = Modifier.semantics { heading() }
            )
            ui.state.savedAt?.let { Text(stringResource(R.string.stock_subtitle, stamp(it)), style = MaterialTheme.typography.bodyMedium) }
        }
        IconButton(onClick = openCheck) {
            Icon(painterResource(DsR.drawable.sb_ic_edit), contentDescription = stringResource(R.string.stock_count))
        }
        if (openIntake != null) {
            IconButton(onClick = openIntake) {
                Icon(painterResource(DsR.drawable.sb_ic_add), contentDescription = stringResource(R.string.stock_intake_title))
            }
        }
    }
}

@Composable
private fun SavedCopy(savedAt: Long?, onRetry: () -> Unit) {
    val spacing = StockbridgeTheme.spacing
    Row(
        Modifier.fillMaxWidth().padding(start = LedgerMargin.contentStart, end = spacing.gutter, bottom = spacing.s),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            stringResource(
                R.string.stock_saved_copy,
                savedAt?.let {
                    stamp(it)
                }.orEmpty()
            ),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        StockbridgeButton(stringResource(R.string.stock_retry), onRetry, kind = ButtonKind.Text)
    }
}

@Composable
private fun NeedsYou(item: StockItemOut, giveCount: Int, openOffer: (String) -> Unit) {
    val spacing = StockbridgeTheme.spacing
    val title =
        when {
            giveCount > 1 && item.waitingRequestKind == "give" ->
                pluralStringResource(R.plurals.stock_needs_multi_offers, giveCount, giveCount)

            item.onShelf == 0 -> stringResource(R.string.stock_needs_sold_out, item.name)

            else -> stringResource(R.string.stock_needs_at_risk, item.name)
        }
    val body =
        if (item.waitingRequestKind == "take") {
            // The offer's own quantity is on the offer screen; the shelf count is not it.
            stringResource(R.string.stock_needs_offer_take)
        } else {
            stringResource(R.string.stock_needs_offer_give)
        }
    PaperChit(Modifier.padding(start = LedgerMargin.contentStart, end = spacing.gutter, bottom = spacing.m)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(body, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.width(spacing.m))
            StockbridgeButton(stringResource(R.string.stock_see_offer), { item.waitingRequestId?.let(openOffer) })
        }
    }
}

@Composable
private fun Filters(filter: StockFilter, onFilter: (StockFilter) -> Unit) {
    val spacing = StockbridgeTheme.spacing
    val options = listOf(
        StockFilter.All to R.string.stock_all,
        StockFilter.Expiring to R.string.stock_expiring,
        StockFilter.Low to R.string.stock_low
    )
    SingleChoiceSegmentedButtonRow(
        Modifier.fillMaxWidth().padding(start = LedgerMargin.contentStart, end = spacing.gutter, bottom = spacing.s)
    ) {
        options.forEachIndexed { i, (f, text) ->
            SegmentedButton(
                colors = paperSegmentColors(),
                selected = filter == f,
                onClick = { onFilter(f) },
                shape = SegmentedButtonDefaults.itemShape(i, options.size)
            ) { Text(stringResource(text), maxLines = 1) }
        }
    }
}

@Composable
private fun ListHeader() {
    val spacing = StockbridgeTheme.spacing
    Column(Modifier.padding(start = LedgerMargin.contentStart, end = spacing.gutter, top = spacing.s)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                stringResource(R.string.stock_on_your_shelf),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Text(stringResource(R.string.stock_packs_left), style = MaterialTheme.typography.bodyMedium)
        }
        HorizontalDivider(color = StockbridgeTheme.colors.ink, modifier = Modifier.padding(top = spacing.xs))
    }
}

/** One ledger line: pack, name, fate with its date, the cover bar in words, and the big count on the right. */
@Composable
fun StockRow(item: StockItemOut, openItem: (String) -> Unit, modifier: Modifier = Modifier) {
    val spacing = StockbridgeTheme.spacing
    val key = StockRules.keyLot(item)
    val fate = StockRules.fateOf(key?.fate)
    val status = statusLine(item)
    val open = stringResource(R.string.stock_open_item, item.name)
    val label = stringResource(R.string.stock_row_label, "${item.name} ${item.pack}", item.onShelf, status)
    Surface(
        color = StockbridgeTheme.colors.card,
        contentColor = StockbridgeTheme.colors.ink,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = spacing.touchTarget)
            .clickable(onClickLabel = open, role = Role.Button) { openItem(item.itemId) }
            .clearAndSetSemantics { contentDescription = label }
    ) {
        Column(Modifier.padding(start = LedgerMargin.contentStart, end = spacing.gutter, top = spacing.m)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(spacing.xxxl)
                        .clip(StockbridgeShapeTokens.chip)
                        .background(StockbridgeTheme.colors.paper),
                    contentAlignment = Alignment.Center
                ) {
                    val photo = packPhoto(item.itemId)
                    if (photo != null) {
                        Image(
                            painterResource(photo),
                            contentDescription = null,
                            modifier = Modifier.size(spacing.xxxl)
                        )
                    } else {
                        Icon(
                            painterResource(DsR.drawable.sb_ic_inventory_2),
                            contentDescription = null,
                            tint = StockbridgeTheme.colors.inkSoft,
                            modifier = Modifier.size(spacing.l)
                        )
                    }
                }
                Spacer(Modifier.width(spacing.m))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    Text(
                        stringResource(R.string.stock_item_name_pack, item.name, item.pack).trim(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (fate != null && key != null && item.onShelf > 0) {
                            FateTag(fate)
                            Spacer(Modifier.width(spacing.s))
                            Text(
                                stringResource(R.string.stock_by_date, shortDate(key.expiryOn)),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        } else {
                            Text(status, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    CoverBar(item, fate)
                }
                Spacer(Modifier.width(spacing.m))
                Text(
                    item.onShelf.toString(),
                    style = MaterialTheme.typography.headlineMediumEmphasized.tabularFigures(),
                    textAlign = TextAlign.End
                )
            }
            HorizontalDivider(color = StockbridgeTheme.colors.rule, modifier = Modifier.padding(top = spacing.m))
        }
    }
}

/** Days of cover: a fixed-width ruled bar and the same thing in words, never colour alone. */
@Composable
private fun CoverBar(item: StockItemOut, fate: Fate?) {
    val days = StockRules.coverDays(item) ?: return
    if (item.onShelf == 0) return
    val spacing = StockbridgeTheme.spacing
    val colors = StockbridgeTheme.colors
    val fill: Color =
        when (fate) {
            Fate.WillExpire -> colors.fateExpire
            Fate.Claim -> colors.fateClaim
            Fate.CuttingClose -> colors.fateClose
            Fate.SellsInTime -> colors.fateSells
            null -> colors.ink
        }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(spacing.xxxl * 2).height(spacing.xs).clip(MaterialTheme.shapes.extraSmall).background(colors.rule)) {
            Box(Modifier.fillMaxWidth(StockRules.coverFraction(item)).height(spacing.xs).background(fill))
        }
        Spacer(Modifier.width(spacing.s))
        Text(
            if (days < 1) stringResource(R.string.stock_cover_less_day) else stringResource(R.string.stock_cover, days),
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun statusLine(item: StockItemOut): String = when {
    item.onShelf == 0 && item.waitingRequestId != null -> stringResource(R.string.stock_sold_out_offer)
    item.onShelf == 0 -> stringResource(R.string.stock_sold_out)
    item.perDay == null && item.fate == null -> stringResource(R.string.stock_no_pace)
    item.perDay == 0.0 -> stringResource(R.string.stock_not_selling)
    else -> StockRules.fateOf(StockRules.keyLot(item)?.fate)?.let { fateWords(it) } ?: ""
}

@Composable
private fun fateWords(f: Fate): String = stringResource(
    when (f) {
        Fate.SellsInTime -> DsR.string.sb_fate_sells
        Fate.CuttingClose -> DsR.string.sb_fate_close
        Fate.WillExpire -> DsR.string.sb_fate_expire
        Fate.Claim -> DsR.string.sb_fate_claim
    }
)

/** "Sun 6 Dec" in the app's language. */
fun shortDate(iso: String): String = runCatching {
    LocalDate.parse(iso).format(DateTimeFormatter.ofPattern(SHORT_DATE, Locale.getDefault()))
}.getOrDefault(iso)

/** "Friday 4 Dec, 3:50 pm" for the time the list was read. */
fun stamp(epochMs: Long): String = Instant
    .ofEpochMilli(epochMs)
    .atZone(com.teamterra.stockbridge.feature.stock.alert.ExpiryAlerts.ShopZone)
    .format(DateTimeFormatter.ofPattern(STAMP, Locale.getDefault()))

private const val SHORT_DATE = "EEE d MMM"
private const val STAMP = "EEEE d MMM, h:mm a"

internal const val STOCK_LIST_TAG = "stock_list"
