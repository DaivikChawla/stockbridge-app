package com.teamterra.stockbridge.shop.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.teamterra.stockbridge.core.data.settings.ThemeMode
import com.teamterra.stockbridge.core.designsystem.R as DsR
import com.teamterra.stockbridge.core.designsystem.component.EmptyState
import com.teamterra.stockbridge.core.designsystem.component.Wordmark
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.model.api.ConsentKind
import com.teamterra.stockbridge.core.network.realtime.StreamState
import com.teamterra.stockbridge.core.ui.CatalogueScreen
import com.teamterra.stockbridge.core.ui.ConnectionStatus
import com.teamterra.stockbridge.core.ui.LinkRow
import com.teamterra.stockbridge.core.ui.NavItem
import com.teamterra.stockbridge.core.ui.SbNavigationBar
import com.teamterra.stockbridge.core.ui.SbTopBar
import com.teamterra.stockbridge.core.ui.SettingsScreen
import com.teamterra.stockbridge.core.ui.ShellViewModel
import com.teamterra.stockbridge.feature.bills.BillDetailRoute
import com.teamterra.stockbridge.feature.bills.BillsRoute
import com.teamterra.stockbridge.feature.books.khata.KhataCustomerRoute
import com.teamterra.stockbridge.feature.books.khata.KhataRoute
import com.teamterra.stockbridge.feature.books.reorder.ReorderRoute
import com.teamterra.stockbridge.feature.books.report.ReportRoute
import com.teamterra.stockbridge.feature.counter.ui.CounterNav
import com.teamterra.stockbridge.feature.counter.ui.CounterRoute
import com.teamterra.stockbridge.feature.counter.ui.ManualRoute
import com.teamterra.stockbridge.feature.onboarding.AboutContent
import com.teamterra.stockbridge.feature.onboarding.ConsentAgainScreen
import com.teamterra.stockbridge.feature.onboarding.OnboardingHost
import com.teamterra.stockbridge.feature.onboarding.OnboardingViewModel
import com.teamterra.stockbridge.feature.onboarding.ShopSettingsSections
import com.teamterra.stockbridge.feature.onboarding.Step
import com.teamterra.stockbridge.feature.requests.ui.CountRoute
import com.teamterra.stockbridge.feature.requests.ui.DocumentRoute
import com.teamterra.stockbridge.feature.requests.ui.HistoryRoute
import com.teamterra.stockbridge.feature.requests.ui.InboxRoute
import com.teamterra.stockbridge.feature.requests.ui.OfferRoute
import com.teamterra.stockbridge.feature.stock.ui.StockCheckRoute
import com.teamterra.stockbridge.feature.stock.ui.StockItemRoute
import com.teamterra.stockbridge.feature.stock.ui.StockRoute
import com.teamterra.stockbridge.shop.DebugMenu
import com.teamterra.stockbridge.shop.R

private data class TopLevel(val route: Any, val label: Int, val icon: Int)

private val TopLevels =
    listOf(
        TopLevel(Home, R.string.dest_home, DsR.drawable.sb_ic_home),
        TopLevel(Counter, R.string.dest_counter, DsR.drawable.sb_ic_point_of_sale),
        TopLevel(Requests, R.string.dest_requests, DsR.drawable.sb_ic_inbox),
        TopLevel(Stock, R.string.dest_stock, DsR.drawable.sb_ic_inventory_2),
        TopLevel(Bills, R.string.dest_bills, DsR.drawable.sb_ic_receipt_long)
    )

/** The shop app: five destinations in the bottom bar; Khata, Reorder, the report and Settings open from Home. */
@Composable
fun ShopApp(
    shell: ShellViewModel,
    link: DeepLink? = null,
    onLinkOpened: () -> Unit = {},
    onboarding: OnboardingViewModel = hiltViewModel()
) {
    // Language, sign-in and consent come first (prompt 19); the main screens open only when onboarding is done.
    val entry by onboarding.state.collectAsStateWithLifecycle()
    if (entry.step != Step.Done) {
        OnboardingHost(onboarding)
        return
    }
    MainShell(shell, link, onLinkOpened)
}

@Composable
private fun MainShell(shell: ShellViewModel, link: DeepLink?, onLinkOpened: () -> Unit, links: ShopLinksViewModel = hiltViewModel()) {
    val nav = rememberNavController()
    // A tapped notification opens its offer or bill, only for the shop this login belongs to.
    LaunchedEffect(link) {
        val l = link ?: return@LaunchedEffect
        if (links.allowed(l)) {
            // Not launchSingleTop: that would reuse an open offer's screen (and its ViewModel) for another offer.
            // The same offer already on top is left as it is.
            val top = nav.currentBackStackEntry
            val open =
                when (l.kind) {
                    DeepLink.Kind.Offer -> top?.destination?.hasRoute<OfferDetail>() == true && top.toRoute<OfferDetail>().requestId == l.id

                    DeepLink.Kind.Bill -> top?.destination?.hasRoute<BillDetail>() == true && top.toRoute<BillDetail>().saleId == l.id

                    DeepLink.Kind.Stock -> false

                    // Always opened fresh, so a new count is read even when the screen is already up.
                    DeepLink.Kind.Count -> false
                }
            if (!open) {
                when (l.kind) {
                    DeepLink.Kind.Offer -> nav.navigate(OfferDetail(l.id))

                    DeepLink.Kind.Bill -> nav.navigate(BillDetail(l.id))

                    DeepLink.Kind.Count -> nav.navigate(Counts) { popUpTo<Counts> { inclusive = true } }

                    DeepLink.Kind.Stock -> {
                        links.showExpiring()
                        // The alert opens the Stock list itself, not a saved item or count screen on its tab.
                        nav.navigate(Stock) {
                            popUpTo(nav.graph.findStartDestination().id)
                            launchSingleTop = true
                        }
                    }
                }
            }
        }
        onLinkOpened()
    }
    val entry by nav.currentBackStackEntryAsState()
    val destination = entry?.destination
    val onTopLevel = TopLevels.any { top -> destination?.hierarchy?.any { it.hasRoute(top.route::class) } == true }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            if (onTopLevel) {
                SbNavigationBar(
                    TopLevels.map { top ->
                        NavItem(
                            label = stringResource(top.label),
                            icon = top.icon,
                            selected = destination?.hierarchy?.any { it.hasRoute(top.route::class) } == true,
                            onClick = { nav.navigateTopLevel(top.route) }
                        )
                    }
                )
            }
        }
    ) { padding ->
        ShopNavHost(nav, shell, Modifier.padding(padding).consumeWindowInsets(padding))
    }
}

@Composable
private fun ShopNavHost(nav: NavHostController, shell: ShellViewModel, modifier: Modifier) {
    val settings by shell.settings.collectAsStateWithLifecycle()
    NavHost(navController = nav, startDestination = Home, modifier = modifier) {
        composable<Home> { HomeScreen(shell, open = { nav.navigate(it) }) }
        ShopPlaceholders.forEach { spec ->
            when (spec.route) {
                Counter -> composable<Counter> {
                    CounterRoute(
                        CounterNav(
                            openSettings = { nav.navigate(Settings) },
                            openBills = { nav.navigateTopLevel(Bills) },
                            openManual = { nav.navigate(Manual) },
                            openBill = { nav.navigate(BillDetail(it)) }
                        )
                    )
                }

                Requests -> composable<Requests> {
                    InboxRoute(
                        openOffer = { nav.navigate(OfferDetail(it)) },
                        openHistory = { nav.navigate(RecentOffers) },
                        openCounts = { nav.navigate(Counts) }
                    )
                }

                Stock -> composable<Stock> {
                    StockRoute(
                        openItem = { nav.navigate(StockItem(it)) },
                        openOffer = { nav.navigate(OfferDetail(it)) },
                        openCheck = { nav.navigate(StockCheck) }
                    )
                }

                Bills -> composable<Bills> { BillsRoute(openBill = { nav.navigate(BillDetail(it)) }) }

                // One Manual bill from the Auto counter (a payment with nothing heard, a late alert, or Home).
                Manual -> composable<Manual> {
                    ManualRoute(onBack = { nav.popBackStack() }, openBill = { nav.navigate(BillDetail(it)) })
                }

                Khata -> composable<Khata> {
                    KhataRoute(onBack = { nav.popBackStack() }, openCustomer = { nav.navigate(KhataCustomer(it)) })
                }

                Reorder -> composable<Reorder> { ReorderRoute(onBack = { nav.popBackStack() }) }

                Report -> composable<Report> { ReportRoute(onBack = { nav.popBackStack() }, openOffer = { nav.navigate(OfferDetail(it)) }) }
            }
        }
        composable<BillDetail> { BillDetailRoute(onBack = { nav.popBackStack() }) }
        composable<StockItem> {
            StockItemRoute(
                onBack = { nav.popBackStack() },
                openOffer = { nav.navigate(OfferDetail(it)) },
                openDocument = { nav.navigate(DocumentView(it)) }
            )
        }
        composable<StockCheck> { StockCheckRoute(onBack = { nav.popBackStack() }) }
        composable<KhataCustomer> { KhataCustomerRoute(onBack = { nav.popBackStack() }) }
        composable<OfferDetail> { OfferRoute(onBack = { nav.popBackStack() }) }
        composable<RecentOffers> { HistoryRoute(onBack = { nav.popBackStack() }, openDocument = { nav.navigate(DocumentView(it)) }) }
        composable<DocumentView> { DocumentRoute(onBack = { nav.popBackStack() }) }
        composable<Counts> { CountRoute(onBack = { nav.popBackStack() }, openDocument = { nav.navigate(DocumentView(it)) }) }
        composable<Settings> {
            SettingsScreen(
                theme = settings?.theme ?: ThemeMode.System,
                onTheme = shell::setTheme,
                onBack = { nav.popBackStack() },
                onOpenCatalogue = { nav.navigate(Catalogue) },
                onOpenDebug = if (DebugMenu != null) ({ nav.navigate(Debug) }) else null,
                sections = {
                    ShopSettingsSections(hiltViewModel(), onOpenAbout = {
                        nav.navigate(About)
                    }, onAskConsent = { nav.navigate(ConsentAgain(it.name)) })
                }
            )
        }
        composable<ConsentAgain> { entry ->
            val kind = ConsentKind.valueOf(entry.toRoute<ConsentAgain>().kind)
            ConsentAgainScreen(kind, hiltViewModel(), onDone = { nav.popBackStack() })
        }
        composable<About> {
            Scaffold(topBar = { SbTopBar(stringResource(R.string.dest_about), onBack = { nav.popBackStack() }) }) { padding ->
                Column(Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(StockbridgeTheme.spacing.gutter)) {
                    AboutContent()
                }
            }
        }
        composable<Catalogue> { CatalogueScreen(onBack = { nav.popBackStack() }) }
        composable<Debug> { DebugMenu?.invoke { nav.popBackStack() } }
    }
}

/** Home for now: who is live, and the screens that open from Home. Prompt 20 builds the real one. */
@Composable
private fun HomeScreen(shell: ShellViewModel, open: (Any) -> Unit) {
    val stream by shell.stream.collectAsStateWithLifecycle()
    val online by shell.online.collectAsStateWithLifecycle()
    HomeContent(stream, online, open)
}

@Composable
private fun HomeContent(stream: StreamState, online: Boolean, open: (Any) -> Unit) {
    val spacing = StockbridgeTheme.spacing
    Scaffold(
        topBar = {
            SbTopBar(title = stringResource(R.string.dest_home)) {
                IconButton(onClick = { open(Settings) }) {
                    Icon(painterResource(DsR.drawable.sb_ic_settings), contentDescription = stringResource(R.string.dest_settings))
                }
            }
        }
    ) { padding ->
        Column(
            Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(PaddingValues(spacing.gutter)),
            verticalArrangement = Arrangement.spacedBy(spacing.m)
        ) {
            Wordmark()
            ConnectionStatus(stream, online)
            EmptyState(stringResource(R.string.home_soon_title), stringResource(R.string.home_soon_body))
            Text(stringResource(R.string.home_more), style = MaterialTheme.typography.titleMedium)
            LinkRow(stringResource(R.string.dest_khata), { open(Khata) })
            LinkRow(stringResource(R.string.dest_reorder), { open(Reorder) })
            LinkRow(stringResource(R.string.dest_report), { open(Report) })
            LinkRow(stringResource(R.string.dest_manual), { open(Manual) })
            LinkRow(stringResource(R.string.dest_settings), { open(Settings) })
        }
    }
}

/** Top-level switch: one copy of each tab on the stack, state saved and restored. */
private fun NavHostController.navigateTopLevel(route: Any) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@com.teamterra.stockbridge.core.designsystem.component.StockbridgePreviews
@Composable
private fun HomePreview() {
    StockbridgeTheme { HomeContent(StreamState.Live(42), online = true, open = {}) }
}
