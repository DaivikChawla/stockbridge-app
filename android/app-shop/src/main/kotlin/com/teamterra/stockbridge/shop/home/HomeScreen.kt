package com.teamterra.stockbridge.shop.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.teamterra.stockbridge.core.designsystem.R as DsR
import com.teamterra.stockbridge.core.designsystem.component.ButtonKind
import com.teamterra.stockbridge.core.designsystem.component.LedgerMargin
import com.teamterra.stockbridge.core.designsystem.component.PaperChit
import com.teamterra.stockbridge.core.designsystem.component.StockbridgeButton
import com.teamterra.stockbridge.core.designsystem.component.StockbridgePreviews
import com.teamterra.stockbridge.core.designsystem.component.Wordmark
import com.teamterra.stockbridge.core.designsystem.component.formatRupees
import com.teamterra.stockbridge.core.designsystem.component.ledgerPaper
import com.teamterra.stockbridge.core.designsystem.component.tabContent
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.designsystem.theme.tabularFigures
import com.teamterra.stockbridge.core.network.realtime.StreamState
import com.teamterra.stockbridge.core.ui.ConnectionStatus
import com.teamterra.stockbridge.core.ui.InfoButton
import com.teamterra.stockbridge.core.ui.LinkRow
import com.teamterra.stockbridge.core.ui.SbTopBar
import com.teamterra.stockbridge.core.ui.ShellViewModel
import com.teamterra.stockbridge.feature.bills.BillsViewModel
import com.teamterra.stockbridge.feature.requests.ui.InboxViewModel
import com.teamterra.stockbridge.feature.stock.ui.StockViewModel
import com.teamterra.stockbridge.shop.R

/** Where Home's taps go. Counter, Requests and Bills are tabs; the rest open on top. */
data class HomeNav(
    val startCounter: () -> Unit = {},
    val openOffers: () -> Unit = {},
    val openBills: () -> Unit = {},
    val openKhata: () -> Unit = {},
    val openReorder: () -> Unit = {},
    val openReport: () -> Unit = {},
    val openDistributors: () -> Unit = {},
    val openManual: () -> Unit = {},
    val openSettings: () -> Unit = {}
)

/**
 * Home: what the owner should do now (review S1, 12 Dec). Offers waiting, today's bills and one big Start counter
 * button; Khata, Reorder, the weekly report, Manual mode and Settings stay one tap away under "More tools".
 * The numbers come from the same view models as the Requests and Bills tabs.
 */
@Composable
fun HomeScreen(
    shell: ShellViewModel,
    nav: HomeNav,
    inbox: InboxViewModel = hiltViewModel(),
    bills: BillsViewModel = hiltViewModel(),
    stock: StockViewModel = hiltViewModel()
) {
    val stream by shell.stream.collectAsStateWithLifecycle()
    val online by shell.online.collectAsStateWithLifecycle()
    val inboxUi by inbox.ui.collectAsStateWithLifecycle()
    val billsUi by bills.ui.collectAsStateWithLifecycle()
    val stockUi by stock.ui.collectAsStateWithLifecycle()
    HomeContent(
        stream = stream,
        online = online,
        offers = HomeCards.offers(inboxUi),
        bills = HomeCards.bills(billsUi),
        shopName = stockUi.who.shopName,
        nav = nav,
        retryOffers = inbox::refresh,
        retryBills = bills::refresh
    )
}

@Composable
fun HomeContent(
    stream: StreamState,
    online: Boolean,
    offers: HomeOffers,
    bills: HomeBills,
    nav: HomeNav,
    shopName: String? = null,
    retryOffers: () -> Unit = {},
    retryBills: () -> Unit = {}
) {
    val spacing = StockbridgeTheme.spacing
    Scaffold(
        topBar = {
            SbTopBar(title = stringResource(R.string.dest_home)) {
                InfoButton(
                    title = stringResource(R.string.home_info_title),
                    points =
                        listOf(
                            stringResource(R.string.home_info_1),
                            stringResource(R.string.home_info_2),
                            stringResource(R.string.home_info_3)
                        )
                )
                IconButton(onClick = nav.openSettings) {
                    Icon(painterResource(DsR.drawable.sb_ic_settings), contentDescription = stringResource(R.string.dest_settings))
                }
            }
        }
    ) { padding ->
        val scroll = rememberScrollState()
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .ledgerPaper(scroll)
                .tabContent()
                .verticalScroll(scroll)
                .padding(start = LedgerMargin.contentStart, end = spacing.gutter, top = spacing.l, bottom = spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(spacing.m)
        ) {
            Wordmark()
            shopName?.let {
                Text(it, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            ConnectionStatus(stream, online)
            OffersCard(offers, nav.openOffers, retryOffers)
            BillsCard(bills, nav.openBills, retryBills)
            // The one filled button on Home: always on, whatever the network says (bills wait in the outbox).
            StockbridgeButton(
                stringResource(R.string.home_start_counter),
                nav.startCounter,
                Modifier.fillMaxWidth().heightIn(min = spacing.xxxl + spacing.l)
            )
            Text(
                stringResource(R.string.purpose_counter),
                style = MaterialTheme.typography.bodyMedium,
                color = StockbridgeTheme.colors.inkSoft
            )
            Text(
                stringResource(R.string.home_more),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = spacing.m).semantics { heading() }
            )
            Column {
                LinkRow(stringResource(R.string.dest_khata), nav.openKhata)
                LinkRow(stringResource(R.string.dest_reorder), nav.openReorder)
                LinkRow(stringResource(R.string.dest_report), nav.openReport)
                LinkRow(stringResource(R.string.dest_distributors), nav.openDistributors)
                LinkRow(stringResource(R.string.dest_manual), nav.openManual)
            }
        }
    }
}

@Composable
private fun OffersCard(offers: HomeOffers, onOpen: () -> Unit, onRetry: () -> Unit) {
    HomeCard(stringResource(R.string.home_offers_title), stringResource(R.string.home_offers_open), onOpen) {
        when (offers.load) {
            CardLoad.Loading -> Quiet(stringResource(R.string.home_loading))

            CardLoad.Failed -> Failed(onRetry)

            CardLoad.Ready ->
                if (offers.waiting == 0) {
                    if (offers.answered > 0) {
                        Quiet(pluralStringResource(R.plurals.home_offers_answered, offers.answered, offers.answered))
                    } else {
                        Quiet(stringResource(R.string.home_offers_none))
                    }
                } else {
                    Big(pluralStringResource(R.plurals.home_offers_waiting, offers.waiting, offers.waiting))
                }
        }
    }
}

@Composable
private fun BillsCard(bills: HomeBills, onOpen: () -> Unit, onRetry: () -> Unit) {
    HomeCard(stringResource(R.string.home_bills_title), stringResource(R.string.home_bills_open), onOpen) {
        when (bills.load) {
            CardLoad.Loading -> Quiet(stringResource(R.string.home_loading))

            CardLoad.Failed -> Failed(onRetry)

            CardLoad.Ready -> {
                if (bills.empty) {
                    Quiet(stringResource(R.string.home_bills_none))
                } else {
                    Big(pluralStringResource(R.plurals.home_bills_today, bills.count, bills.count, formatRupees(bills.totalPaise)))
                }
                if (bills.sending > 0) {
                    Quiet(pluralStringResource(R.plurals.home_bills_sending, bills.sending, bills.sending))
                }
                if (bills.needYou > 0) {
                    Text(
                        pluralStringResource(R.plurals.home_bills_need_you, bills.needYou, bills.needYou),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

/** A paper chit that opens a tab: a title, a line or two, and a chevron. The whole chit is one 48 dp+ target. */
@Composable
private fun HomeCard(title: String, openLabel: String, onOpen: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val spacing = StockbridgeTheme.spacing
    PaperChit(Modifier.heightIn(min = spacing.touchTarget).clickable(onClickLabel = openLabel, role = Role.Button, onClick = onOpen)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                content()
            }
            Icon(painterResource(DsR.drawable.sb_ic_chevron_right), contentDescription = null, tint = StockbridgeTheme.colors.inkSoft)
        }
    }
}

@Composable
private fun Big(text: String) {
    Text(text, style = MaterialTheme.typography.titleLarge.tabularFigures())
}

@Composable
private fun Quiet(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, color = StockbridgeTheme.colors.inkSoft)
}

@Composable
private fun Failed(onRetry: () -> Unit) {
    Quiet(stringResource(R.string.home_failed))
    StockbridgeButton(stringResource(R.string.home_retry), onRetry, kind = ButtonKind.Text)
}

@StockbridgePreviews
@Composable
private fun HomeReadyPreview() {
    StockbridgeTheme {
        HomeContent(
            StreamState.Live(42),
            online = true,
            offers = HomeOffers(CardLoad.Ready, waiting = 2),
            bills = HomeBills(CardLoad.Ready, count = 14, totalPaise = 186_000, needYou = 1),
            nav = HomeNav()
        )
    }
}

@StockbridgePreviews
@Composable
private fun HomeEmptyPreview() {
    StockbridgeTheme {
        HomeContent(
            StreamState.Live(42),
            online = true,
            offers = HomeOffers(CardLoad.Ready),
            bills = HomeBills(CardLoad.Ready),
            nav = HomeNav()
        )
    }
}

@StockbridgePreviews
@Composable
private fun HomeLoadingPreview() {
    StockbridgeTheme {
        HomeContent(StreamState.Connecting(1), online = true, offers = HomeOffers(), bills = HomeBills(), nav = HomeNav())
    }
}

@StockbridgePreviews
@Composable
private fun HomeErrorPreview() {
    StockbridgeTheme {
        HomeContent(
            StreamState.Connecting(1),
            online = false,
            offers = HomeOffers(CardLoad.Failed),
            bills = HomeBills(CardLoad.Failed),
            nav = HomeNav()
        )
    }
}
