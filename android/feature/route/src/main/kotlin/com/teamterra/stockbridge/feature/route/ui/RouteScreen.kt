package com.teamterra.stockbridge.feature.route.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetScaffoldState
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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.teamterra.stockbridge.core.designsystem.R as DsR
import com.teamterra.stockbridge.core.designsystem.component.ButtonKind
import com.teamterra.stockbridge.core.designsystem.component.EmptyState
import com.teamterra.stockbridge.core.designsystem.component.ErrorState
import com.teamterra.stockbridge.core.designsystem.component.LoadingState
import com.teamterra.stockbridge.core.designsystem.component.PaperChit
import com.teamterra.stockbridge.core.designsystem.component.StockbridgeButton
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.ui.ConnectionStatus
import com.teamterra.stockbridge.core.ui.SbTopBar
import com.teamterra.stockbridge.feature.route.R
import com.teamterra.stockbridge.feature.route.data.RouteDay
import com.teamterra.stockbridge.feature.route.data.RouteLoad
import com.teamterra.stockbridge.feature.route.data.Visit

/** The route: the map on top, the stops in order in a sheet below. A pin and its row pick each other. */
@Composable
fun RouteScreen(onBack: () -> Unit, onOpenStop: (String) -> Unit, vm: RouteViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current
    var granted by remember { mutableStateOf(hasLocation(context)) }
    var asked by rememberSaveable { mutableStateOf(false) }
    var dismissed by rememberSaveable { mutableStateOf(false) }
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            asked = true
            granted = result.values.any { it }
        }
    // Permission can be taken away in Settings while the app is in the background.
    LifecycleResumeEffect(Unit) {
        granted = hasLocation(context)
        onPauseOrDispose { }
    }
    RouteContent(
        ui = ui,
        location = LocationAsk(granted, asked, dismissed),
        onBack = onBack,
        onSelect = vm::select,
        onOpenStop = onOpenStop,
        onNavigate = { v -> navigateTo(context, v, resources.getString(R.string.rt_no_maps_app, v.address)) },
        onAllowLocation = {
            launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        },
        onLocationSettings = {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
        },
        onDismissLocation = { dismissed = true },
        onRetry = vm::retry,
        onChangeSeen = vm::changeSeen
    )
}

/** Where the location question stands: [granted], refused after [asked], or put away for this visit. */
data class LocationAsk(val granted: Boolean, val asked: Boolean, val dismissed: Boolean)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RouteContent(
    ui: RouteUi,
    location: LocationAsk,
    onBack: () -> Unit,
    onSelect: (String?) -> Unit,
    onOpenStop: (String) -> Unit,
    onNavigate: (Visit) -> Unit,
    onAllowLocation: () -> Unit,
    onLocationSettings: () -> Unit,
    onDismissLocation: () -> Unit,
    onRetry: () -> Unit,
    onChangeSeen: () -> Unit
) {
    val spacing = StockbridgeTheme.spacing
    val day = ui.route.day
    val sheet = rememberBottomSheetScaffoldState()
    // A pick-up and a drop at one shop share a pin: a tap there asks which one.
    var here by remember { mutableStateOf<List<String>>(emptyList()) }
    BottomSheetScaffold(
        scaffoldState = sheet,
        sheetPeekHeight = SHEET_PEEK,
        sheetContainerColor = MaterialTheme.colorScheme.background,
        topBar = {
            SbTopBar(title = day?.let { routeTitle(it.routeName, it.runOn) } ?: stringResource(R.string.rt_map_title), onBack = onBack) {
                ConnectionStatus(ui.stream, ui.online, Modifier.padding(end = spacing.s))
            }
        },
        sheetContent = {
            when {
                day == null && ui.route.load == RouteLoad.Loading -> LoadingState(Modifier.padding(spacing.l))

                day == null && ui.route.load == RouteLoad.Failed ->
                    ErrorState(
                        stringResource(R.string.rt_load_failed_title),
                        stringResource(R.string.rt_load_failed_body),
                        Modifier.padding(spacing.l),
                        onRetry
                    )

                day == null || day.visits.isEmpty() ->
                    EmptyState(
                        stringResource(R.string.rt_no_plan_title),
                        stringResource(R.string.rt_no_plan_body),
                        Modifier.padding(spacing.l),
                        DsR.drawable.sb_ic_inventory_2
                    )

                else -> StopSheet(ui, day, onSelect, onOpenStop, onNavigate, onChangeSeen, onRetry)
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            // The location question and the map credit belong to the map: none without a day to draw.
            if (day == null) return@Box
            RouteMap(
                day = day,
                focusKey = ui.focusKey,
                showLocation = location.granted,
                bottomPadding = SHEET_PEEK,
                onPin = { key ->
                    val tapped = day.visit(key)
                    val same = day.visits.filter { tapped != null && it.lat == tapped.lat && it.lng == tapped.lng }
                    if (same.size > 1) here = same.map { it.key } else onSelect(key)
                },
                contentDescription = stringResource(R.string.rt_map_a11y, day.visits.size)
            )
            Column(Modifier.align(Alignment.TopStart).padding(spacing.m), verticalArrangement = Arrangement.spacedBy(spacing.s)) {
                if (!location.granted &&
                    !location.dismissed
                ) {
                    LocationCard(location.asked, onAllowLocation, onLocationSettings, onDismissLocation)
                }
            }
            Surface(
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = spacing.s, bottom = SHEET_PEEK + spacing.xs)
            ) {
                Text(
                    stringResource(R.string.rt_osm_credit),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = spacing.xs)
                )
            }
        }
    }
    if (here.isNotEmpty() && day != null) {
        AlertDialog(
            onDismissRequest = { here = emptyList() },
            title = { Text(stringResource(R.string.rt_pick_visit)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.s)) {
                    here.mapNotNull { day.visit(it) }.forEach { v ->
                        StockbridgeButton(
                            stringResource(R.string.rt_line, stringResource(R.string.rt_stop_title, v.number), actionWord(v.action)),
                            {
                                here = emptyList()
                                onSelect(v.key)
                            },
                            Modifier.fillMaxWidth(),
                            kind = ButtonKind.Outlined
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = { StockbridgeButton(stringResource(R.string.rt_cancel), { here = emptyList() }, kind = ButtonKind.Text) }
        )
    }
}

@Composable
private fun StopSheet(
    ui: RouteUi,
    day: RouteDay,
    onSelect: (String?) -> Unit,
    onOpenStop: (String) -> Unit,
    onNavigate: (Visit) -> Unit,
    onChangeSeen: () -> Unit,
    onRetry: () -> Unit
) {
    val spacing = StockbridgeTheme.spacing
    val list = rememberLazyListState()
    val focus = ui.focusKey
    // A pin tapped on the map opens its card at the top of the sheet, where Navigate and Open stop are.
    LaunchedEffect(ui.selectedKey) {
        if (ui.selectedKey != null) list.animateScrollToItem(0)
    }
    LazyColumn(
        state = list,
        contentPadding = PaddingValues(start = spacing.gutter, end = spacing.gutter, bottom = spacing.xxl),
        verticalArrangement = Arrangement.spacedBy(spacing.s),
        modifier = Modifier.fillMaxWidth()
    ) {
        item(key = "focus") {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.s)) {
                ui.route.newVersion?.let { ChangedSlip(it, day.changedCount, onChangeSeen, notes = ui.route.replanNotes) }
                StaleSlip(ui.route.freshness, onRetry.takeUnless { ui.refreshing })
                day.visit(focus ?: "")?.let { FocusCard(it, ui.route.actionable, onOpenStop, onNavigate) }
                Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = spacing.s)) {
                    Text(
                        stringResource(R.string.rt_stops_in_order),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f).semantics {
                            heading()
                        }
                    )
                    Text(
                        stringResource(R.string.rt_progress, day.summary.done, day.summary.stops),
                        style = MaterialTheme.typography.bodyMedium,
                        color = StockbridgeTheme.colors.inkSoft
                    )
                }
            }
        }
        items(day.visits, key = { it.key }) { v ->
            VisitRow(v, highlighted = v.key == focus, onClick = { onSelect(v.key) }, modifier = Modifier.animateItem())
        }
    }
}

/** The stop in focus, opened up: what to do there and the two ways on. */
@Composable
private fun FocusCard(visit: Visit, actionable: Boolean, onOpenStop: (String) -> Unit, onNavigate: (Visit) -> Unit) {
    val spacing = StockbridgeTheme.spacing
    PaperChit {
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.m), verticalAlignment = Alignment.CenterVertically) {
            NumberTile(visit.number, muted = false)
            Column(Modifier.weight(1f)) {
                Text(visit.shopName, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                Text(visit.address, style = MaterialTheme.typography.bodyMedium, color = StockbridgeTheme.colors.inkSoft)
            }
            VisitTag(visit)
        }
        Box(Modifier.padding(vertical = spacing.s)) { ActionText(visit, muted = false) }
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.s)) {
            StockbridgeButton(
                stringResource(R.string.rt_navigate),
                { onNavigate(visit) },
                Modifier.weight(1f).heightIn(min = MAIN_BUTTON),
                enabled = actionable
            )
            StockbridgeButton(stringResource(R.string.rt_open_stop), {
                onOpenStop(visit.key)
            }, Modifier.weight(1f).heightIn(min = MAIN_BUTTON), kind = ButtonKind.Outlined)
        }
    }
}

/** Asked in context, with the reason, before the system dialog. Refusing changes nothing else. */
@Composable
private fun LocationCard(asked: Boolean, onAllow: () -> Unit, onSettings: () -> Unit, onDismiss: () -> Unit) {
    val spacing = StockbridgeTheme.spacing
    PaperChit(Modifier.padding(end = spacing.xxxl)) {
        Text(
            stringResource(R.string.rt_location_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics {
                heading()
            }
        )
        Text(
            stringResource(if (asked) R.string.rt_location_off else R.string.rt_location_body),
            style = MaterialTheme.typography.bodyMedium,
            color = StockbridgeTheme.colors.inkSoft
        )
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.s), modifier = Modifier.padding(top = spacing.s)) {
            if (asked) {
                StockbridgeButton(stringResource(R.string.rt_location_settings), onSettings, kind = ButtonKind.Tonal)
            } else {
                StockbridgeButton(stringResource(R.string.rt_location_allow), onAllow, kind = ButtonKind.Tonal)
            }
            StockbridgeButton(stringResource(R.string.rt_location_not_now), onDismiss, kind = ButtonKind.Text)
        }
    }
}

private fun hasLocation(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

private val SHEET_PEEK = 300.dp
