package com.teamterra.stockbridge.delivery.navigation

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.teamterra.stockbridge.core.data.settings.ThemeMode
import com.teamterra.stockbridge.core.designsystem.R as DsR
import com.teamterra.stockbridge.core.designsystem.component.LoadingState
import com.teamterra.stockbridge.core.designsystem.component.leavingTakesNoTaps
import com.teamterra.stockbridge.core.designsystem.component.rememberGlide
import com.teamterra.stockbridge.core.designsystem.component.solidPage
import com.teamterra.stockbridge.core.ui.CatalogueScreen
import com.teamterra.stockbridge.core.ui.Heading
import com.teamterra.stockbridge.core.ui.SettingsScreen
import com.teamterra.stockbridge.core.ui.ShellViewModel
import com.teamterra.stockbridge.delivery.BuildConfig
import com.teamterra.stockbridge.delivery.DebugMenu
import com.teamterra.stockbridge.delivery.R
import com.teamterra.stockbridge.feature.route.data.RouteAccess
import com.teamterra.stockbridge.feature.route.data.RouteLoad
import com.teamterra.stockbridge.feature.route.ui.AccessProblem
import com.teamterra.stockbridge.feature.route.ui.DeliverySignIn
import com.teamterra.stockbridge.feature.route.ui.RouteScreen
import com.teamterra.stockbridge.feature.route.ui.RouteViewModel
import com.teamterra.stockbridge.feature.route.ui.StopScreen
import com.teamterra.stockbridge.feature.route.ui.TodayScreen

/**
 * The delivery app is one flow, with no bottom bar: Today, Route, Stop. Settings are in the overflow menu.
 * Before any of it: sign in as a delivery partner. Another role, or no route, gets one screen with Sign out.
 */
@Composable
fun DeliveryApp(shell: ShellViewModel, route: RouteViewModel = hiltViewModel()) {
    val ui by route.ui.collectAsStateWithLifecycle()
    when (ui.route.access) {
        RouteAccess.Checking -> LoadingState()

        RouteAccess.SignedOut -> DeliverySignIn()

        RouteAccess.WrongRole, RouteAccess.NoRoute -> AccessProblem(ui.route.access, route::signOut)

        RouteAccess.Ok -> {
            // Asked once the Today page has loaded (with or without a plan), not over the sign-in (judge review R2).
            if (ui.route.load != RouteLoad.Loading) AskForNotifications()
            DeliveryNav(shell, route)
        }
    }
}

/** Android 13 and up: ask once after sign-in, so "your route changed" can reach a closed app. A no is fine. */
@Composable
private fun AskForNotifications() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

@Composable
private fun DeliveryNav(shell: ShellViewModel, route: RouteViewModel) {
    val nav = rememberNavController()
    // Glide for every page change (task 32c), the same as the shop app; predictive back follows the finger linearly.
    val glide = rememberGlide()
    // Back only from the page on top: a second tap on a page already leaving never pops the one under it.
    val open: (Any) -> Unit = { to -> nav.navigate(to) }
    val back: (NavBackStackEntry) -> Unit = { entry -> if (nav.currentBackStackEntry?.id == entry.id) nav.popBackStack() }
    NavHost(
        navController = nav,
        startDestination = Today,
        enterTransition = { glide.enter },
        exitTransition = { glide.exit },
        popEnterTransition = { glide.popEnter },
        popExitTransition = { glide.popExit },
        predictivePopEnterTransition = { glide.predictiveEnter },
        predictivePopExitTransition = { glide.predictiveExit }
    ) {
        page<Today> {
            TodayScreen(
                onStart = { open(Route) },
                onOpenStop = { open(Stop(it)) },
                menu = { OverflowMenu(open = open, onSignOut = route::signOut) },
                vm = route
            )
        }
        page<Route> { RouteScreen(onBack = { back(it) }, onOpenStop = { stop -> open(Stop(stop)) }, vm = route) }
        page<Stop> { entry -> StopScreen(entry.toRoute<Stop>().visitKey, onBack = { back(entry) }, vm = route) }
        page<Settings> {
            val settings by shell.settings.collectAsStateWithLifecycle()
            SettingsScreen(
                theme = settings?.theme ?: ThemeMode.Light,
                onTheme = shell::setTheme,
                onBack = { back(it) },
                // The component catalogue is a developer screen: debug builds only, never the stage demo or release.
                onOpenCatalogue = if (BuildConfig.DEBUG) ({ open(Catalogue) }) else null,
                onOpenDebug = if (DebugMenu != null) ({ open(Debug) }) else null,
                // Said once here and at sign-in, not as a chip on Today (ADR-042); only for a route the server marks synthetic.
                sections = {
                    val day by route.ui.collectAsStateWithLifecycle()
                    if (day.route.day?.synthetic == true) {
                        Heading(stringResource(R.string.demo_data_title))
                        Text(stringResource(R.string.demo_data_body), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            )
        }
        page<Catalogue> { CatalogueScreen(onBack = { back(it) }) }
        page<Debug> { DebugMenu?.invoke { back(it) } }
    }
}

/** Each page is a solid sheet while it glides, and once it is leaving it takes no taps. */
private inline fun <reified T : Any> NavGraphBuilder.page(noinline content: @Composable (NavBackStackEntry) -> Unit) {
    composable<T> { entry -> Box(Modifier.solidPage().leavingTakesNoTaps(this)) { content(entry) } }
}

/** Settings and Sign out, out of the thumb's way. The re-plan, problems at a stop and day end live on Today and the stop. */
@Composable
private fun OverflowMenu(open: (Any) -> Unit, onSignOut: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    // The menu opens from its button only when they share a parent: on its own it was placed at the screen's left edge.
    Box {
        IconButton(onClick = { menu = true }) {
            Icon(painterResource(DsR.drawable.sb_ic_more_vert), contentDescription = stringResource(R.string.more))
        }
        OverflowItems(menu, { menu = false }, open, onSignOut)
    }
}

@Composable
private fun OverflowItems(menu: Boolean, close: () -> Unit, open: (Any) -> Unit, onSignOut: () -> Unit) {
    DropdownMenu(expanded = menu, onDismissRequest = close) {
        DropdownMenuItem(text = { Text(stringResource(R.string.dest_settings)) }, onClick = {
            close()
            open(Settings)
        })
        DropdownMenuItem(text = { Text(stringResource(R.string.sign_out)) }, onClick = {
            close()
            onSignOut()
        })
    }
}
