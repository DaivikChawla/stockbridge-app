package com.teamterra.stockbridge.shop.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.teamterra.stockbridge.core.data.settings.ThemeMode
import com.teamterra.stockbridge.core.designsystem.R as DsR
import com.teamterra.stockbridge.core.designsystem.component.EmptyState
import com.teamterra.stockbridge.core.designsystem.component.PageChange
import com.teamterra.stockbridge.core.designsystem.component.Wordmark
import com.teamterra.stockbridge.core.designsystem.component.pageChange
import com.teamterra.stockbridge.core.designsystem.component.rememberGlide
import com.teamterra.stockbridge.core.designsystem.component.rememberReducedMotion
import com.teamterra.stockbridge.core.designsystem.component.solidPage
import com.teamterra.stockbridge.core.designsystem.component.tabArrival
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
import kotlin.reflect.KClass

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
    val pages = remember(nav) { ShopPages(nav) }
    DisposableEffect(nav) {
        val listener = NavController.OnDestinationChangedListener { _, destination, _ -> pages.arrived(destination.isTopLevel()) }
        nav.addOnDestinationChangedListener(listener)
        onDispose { nav.removeOnDestinationChangedListener(listener) }
    }
    // A tapped notification opens its offer or bill, only for the shop this login belongs to. The page simply appears:
    // never a chain of pages gliding in on top of whatever was open.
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
                pages.jumped()
            }
        }
        onLinkOpened()
    }
    // The NavHost fills the screen and never changes size: the tab bar belongs to each top-level page (task 32c), so a
    // page opened from a tab glides in over its bar, as in the preview Daivik chose, with no jump when it hides.
    ShopNavHost(nav, pages, shell, Modifier.fillMaxSize())
}

/**
 * What the page changes need to know about the shop app's pages: which are tabs, whether the page arriving came by a
 * tab, and which one a notification opened. Plain fields: written by navigation events, read once by the transitions
 * and by a page as it first composes.
 */
private class ShopPages(val nav: NavHostController) {
    private var jumpTo: String? = null
    private var wasTopLevel = false

    /** The last change was between two tabs: the arriving tab's content fades in instead. */
    var byTab = false
        private set

    fun arrived(topLevel: Boolean) {
        byTab = wasTopLevel && topLevel
        wasTopLevel = topLevel
        if (nav.currentBackStackEntry?.id != jumpTo) jumpTo = null
    }

    /** A notification just opened the page on top: it simply appears. */
    fun jumped() {
        jumpTo = nav.currentBackStackEntry?.id
    }

    fun change(from: NavBackStackEntry, to: NavBackStackEntry, reduced: Boolean): PageChange =
        pageChange(from.destination.isTopLevel(), to.destination.isTopLevel(), jump = to.id == jumpTo, reduced = reduced)

    /** A tap opens a page only when the page on top has settled: a second quick tap mid-Glide is dropped. Back always works. */
    fun open(route: Any) {
        if (nav.currentBackStackEntry?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) != false) nav.navigate(route)
    }
}

private fun NavDestination.isTopLevel() = TopLevels.any { top -> hierarchy.any { it.hasRoute(top.route::class) } }

@Composable
private fun ShopNavHost(nav: NavHostController, pages: ShopPages, shell: ShellViewModel, modifier: Modifier) {
    val settings by shell.settings.collectAsStateWithLifecycle()
    // Glide for every page change (task 32c); tabs change in place; reduced motion: screens simply change. Predictive
    // back plays the same Glide along the gesture.
    val reduced = rememberReducedMotion()
    val glide = rememberGlide()
    NavHost(
        navController = nav,
        startDestination = Home,
        modifier = modifier,
        enterTransition = {
            if (pages.change(initialState, targetState, reduced) ==
                PageChange.Glide
            ) {
                glide.enter
            } else {
                EnterTransition.None
            }
        },
        exitTransition = { if (pages.change(initialState, targetState, reduced) == PageChange.Glide) glide.exit else ExitTransition.None },
        popEnterTransition = {
            if (pages.change(initialState, targetState, reduced) ==
                PageChange.Glide
            ) {
                glide.popEnter
            } else {
                EnterTransition.None
            }
        },
        popExitTransition = {
            if (pages.change(initialState, targetState, reduced) ==
                PageChange.Glide
            ) {
                glide.popExit
            } else {
                ExitTransition.None
            }
        },
        predictivePopEnterTransition = {
            if (pages.change(initialState, targetState, reduced) == PageChange.Glide) glide.popEnter else EnterTransition.None
        },
        predictivePopExitTransition = {
            if (pages.change(initialState, targetState, reduced) == PageChange.Glide) glide.popExit else ExitTransition.None
        }
    ) {
        shopGraph(pages, shell, settings?.theme ?: ThemeMode.System)
    }
}

/** A page that opens on top of others: a solid sheet, so nothing shows through it while it glides. */
private inline fun <reified T : Any> NavGraphBuilder.screen(noinline content: @Composable (NavBackStackEntry) -> Unit) {
    composable<T> { entry -> Box(Modifier.solidPage()) { content(entry) } }
}

/**
 * A tab: its content above the tab bar, on one solid sheet. Arriving by a tab, only the content fades in; the bar stays
 * still. The content keeps clear of the navigation bar, which the tab bar already pads for.
 */
private inline fun <reified T : Any> NavGraphBuilder.tab(pages: ShopPages, noinline content: @Composable (NavBackStackEntry) -> Unit) {
    composable<T> { entry ->
        val byTab = remember { pages.byTab }
        Column(Modifier.solidPage()) {
            Box(Modifier.weight(1f).consumeWindowInsets(WindowInsets.navigationBars).tabArrival(byTab)) { content(entry) }
            TabBar(T::class, pages)
        }
    }
}

@Composable
private fun TabBar(current: KClass<*>, pages: ShopPages) {
    SbNavigationBar(
        TopLevels.map { top ->
            NavItem(
                label = stringResource(top.label),
                icon = top.icon,
                selected = top.route::class == current,
                onClick = { if (top.route::class != current) pages.nav.navigateTopLevel(top.route) }
            )
        }
    )
}

private fun NavGraphBuilder.shopGraph(pages: ShopPages, shell: ShellViewModel, theme: ThemeMode) {
    val nav = pages.nav
    tab<Home>(pages) { HomeScreen(shell, open = pages::open) }
    ShopPlaceholders.forEach { spec ->
        when (spec.route) {
            Counter -> tab<Counter>(pages) {
                CounterRoute(
                    CounterNav(
                        openSettings = { pages.open(Settings) },
                        openBills = { nav.navigateTopLevel(Bills) },
                        openManual = { pages.open(Manual) },
                        openBill = { pages.open(BillDetail(it)) }
                    )
                )
            }

            Requests -> tab<Requests>(pages) {
                InboxRoute(
                    openOffer = { pages.open(OfferDetail(it)) },
                    openHistory = { pages.open(RecentOffers) },
                    openCounts = { pages.open(Counts) }
                )
            }

            Stock -> tab<Stock>(pages) {
                StockRoute(
                    openItem = { pages.open(StockItem(it)) },
                    openOffer = { pages.open(OfferDetail(it)) },
                    openCheck = { pages.open(StockCheck) }
                )
            }

            Bills -> tab<Bills>(pages) { BillsRoute(openBill = { pages.open(BillDetail(it)) }) }

            // One Manual bill from the Auto counter (a payment with nothing heard, a late alert, or Home).
            Manual -> screen<Manual> {
                ManualRoute(onBack = { nav.popBackStack() }, openBill = { pages.open(BillDetail(it)) })
            }

            Khata -> screen<Khata> {
                KhataRoute(onBack = { nav.popBackStack() }, openCustomer = { pages.open(KhataCustomer(it)) })
            }

            Reorder -> screen<Reorder> { ReorderRoute(onBack = { nav.popBackStack() }) }

            Report -> screen<Report> { ReportRoute(onBack = { nav.popBackStack() }, openOffer = { pages.open(OfferDetail(it)) }) }
        }
    }
    screen<BillDetail> { BillDetailRoute(onBack = { nav.popBackStack() }) }
    screen<StockItem> {
        StockItemRoute(
            onBack = { nav.popBackStack() },
            openOffer = { pages.open(OfferDetail(it)) },
            openDocument = { pages.open(DocumentView(it)) }
        )
    }
    screen<StockCheck> { StockCheckRoute(onBack = { nav.popBackStack() }) }
    screen<KhataCustomer> { KhataCustomerRoute(onBack = { nav.popBackStack() }) }
    screen<OfferDetail> { OfferRoute(onBack = { nav.popBackStack() }) }
    screen<RecentOffers> { HistoryRoute(onBack = { nav.popBackStack() }, openDocument = { pages.open(DocumentView(it)) }) }
    screen<DocumentView> { DocumentRoute(onBack = { nav.popBackStack() }) }
    screen<Counts> { CountRoute(onBack = { nav.popBackStack() }, openDocument = { pages.open(DocumentView(it)) }) }
    screen<Settings> {
        SettingsScreen(
            theme = theme,
            onTheme = shell::setTheme,
            onBack = { nav.popBackStack() },
            onOpenCatalogue = { pages.open(Catalogue) },
            onOpenDebug = if (DebugMenu != null) ({ pages.open(Debug) }) else null,
            sections = {
                ShopSettingsSections(hiltViewModel(), onOpenAbout = {
                    pages.open(About)
                }, onAskConsent = { pages.open(ConsentAgain(it.name)) })
            }
        )
    }
    screen<ConsentAgain> { entry ->
        val kind = ConsentKind.valueOf(entry.toRoute<ConsentAgain>().kind)
        ConsentAgainScreen(kind, hiltViewModel(), onDone = { nav.popBackStack() })
    }
    screen<About> {
        Scaffold(topBar = { SbTopBar(stringResource(R.string.dest_about), onBack = { nav.popBackStack() }) }) { padding ->
            Column(Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(StockbridgeTheme.spacing.gutter)) {
                AboutContent()
            }
        }
    }
    screen<Catalogue> { CatalogueScreen(onBack = { nav.popBackStack() }) }
    screen<Debug> { DebugMenu?.invoke { nav.popBackStack() } }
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
