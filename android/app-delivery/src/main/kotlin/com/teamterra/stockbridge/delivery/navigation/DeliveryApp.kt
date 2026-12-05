package com.teamterra.stockbridge.delivery.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.teamterra.stockbridge.core.data.settings.ThemeMode
import com.teamterra.stockbridge.core.designsystem.component.EmptyState
import com.teamterra.stockbridge.core.designsystem.component.StockbridgePreviews
import com.teamterra.stockbridge.core.designsystem.component.Wordmark
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.network.realtime.StreamState
import com.teamterra.stockbridge.core.ui.CatalogueScreen
import com.teamterra.stockbridge.core.ui.ConnectionStatus
import com.teamterra.stockbridge.core.ui.LinkRow
import com.teamterra.stockbridge.core.ui.PlaceholderScreen
import com.teamterra.stockbridge.core.ui.SbTopBar
import com.teamterra.stockbridge.core.ui.SettingsScreen
import com.teamterra.stockbridge.core.ui.ShellViewModel
import com.teamterra.stockbridge.delivery.DebugMenu
import com.teamterra.stockbridge.delivery.R
import com.teamterra.stockbridge.core.designsystem.R as DsR

/** The delivery app is one flow, with no bottom bar: Today, Route, Stop. Settings and Day end are in the overflow menu. */
@Composable
fun DeliveryApp(shell: ShellViewModel) {
    val nav = rememberNavController()
    val settings by shell.settings.collectAsStateWithLifecycle()
    val back: () -> Unit = { nav.popBackStack() }
    NavHost(navController = nav, startDestination = Today) {
        composable<Today> { TodayScreen(shell, open = { nav.navigate(it) }) }
        composable<Route> {
            PlaceholderScreen(stringResource(R.string.dest_route), stringResource(R.string.purpose_route), 25, back)
        }
        composable<Stop> { entry ->
            val stop = entry.toRoute<Stop>()
            PlaceholderScreen(stringResource(R.string.dest_stop, stop.stopId), stringResource(R.string.purpose_stop), 25, back)
        }
        composable<Replan> {
            PlaceholderScreen(stringResource(R.string.dest_replan), stringResource(R.string.purpose_replan), 26, back)
        }
        composable<Exceptions> {
            PlaceholderScreen(stringResource(R.string.dest_exceptions), stringResource(R.string.purpose_exceptions), 26, back)
        }
        composable<DayEnd> {
            PlaceholderScreen(stringResource(R.string.dest_day_end), stringResource(R.string.purpose_day_end), 26, back)
        }
        composable<Settings> {
            SettingsScreen(
                theme = settings?.theme ?: ThemeMode.Light,
                onTheme = shell::setTheme,
                onBack = back,
                onOpenCatalogue = { nav.navigate(Catalogue) },
                onOpenDebug = if (DebugMenu != null) ({ nav.navigate(Debug) }) else null,
            )
        }
        composable<Catalogue> { CatalogueScreen(onBack = back) }
        composable<Debug> { DebugMenu?.invoke(back) }
    }
}

@Composable
private fun TodayScreen(shell: ShellViewModel, open: (Any) -> Unit) {
    val stream by shell.stream.collectAsStateWithLifecycle()
    val online by shell.online.collectAsStateWithLifecycle()
    TodayContent(stream, online, open)
}

/** Today for now: who is live, and the screens of the route flow. Prompt 25 builds the real one. */
@Composable
private fun TodayContent(stream: StreamState, online: Boolean, open: (Any) -> Unit) {
    val spacing = StockbridgeTheme.spacing
    var menu by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            SbTopBar(title = stringResource(R.string.dest_today)) {
                IconButton(onClick = { menu = true }) {
                    Icon(painterResource(DsR.drawable.sb_ic_more_vert), contentDescription = stringResource(R.string.more))
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.dest_day_end)) }, onClick = {
                        menu = false
                        open(DayEnd)
                    })
                    DropdownMenuItem(text = { Text(stringResource(R.string.dest_settings)) }, onClick = {
                        menu = false
                        open(Settings)
                    })
                }
            }
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(spacing.gutter),
            verticalArrangement = Arrangement.spacedBy(spacing.m),
        ) {
            Wordmark()
            ConnectionStatus(stream, online)
            EmptyState(stringResource(R.string.today_soon_title), stringResource(R.string.today_soon_body))
            LinkRow(stringResource(R.string.dest_route), { open(Route) })
            LinkRow(stringResource(R.string.dest_stop_sample), { open(Stop("sample")) })
            LinkRow(stringResource(R.string.dest_replan), { open(Replan) })
            LinkRow(stringResource(R.string.dest_exceptions), { open(Exceptions) })
        }
    }
}

@StockbridgePreviews
@Composable
private fun TodayPreview() {
    StockbridgeTheme(darkTheme = false) { TodayContent(StreamState.Connecting(0), online = true, open = {}) }
}
