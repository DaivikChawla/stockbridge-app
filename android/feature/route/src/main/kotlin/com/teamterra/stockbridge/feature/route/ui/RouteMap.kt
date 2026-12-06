package com.teamterra.stockbridge.feature.route.ui

import android.annotation.SuppressLint
import android.content.ComponentCallbacks2
import android.content.res.Configuration
import android.graphics.RectF
import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.feature.route.data.MapFeatures
import com.teamterra.stockbridge.feature.route.data.RouteDay
import kotlin.math.hypot
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.location.LocationComponentActivationOptions
import org.maplibre.android.location.modes.CameraMode
import org.maplibre.android.location.modes.RenderMode
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Point

/** The map's colours, from the theme's tokens (converted once per theme for MapLibre). */
private data class PinColors(val ink: Int, val paper: Int, val next: Int, val selected: Int, val done: Int, val line: Int)

/** Free OpenStreetMap tiles from OpenFreeMap: no key, no limits; MapLibre shows their attribution. */
private object Tiles {
    const val LIGHT = "https://tiles.openfreemap.org/styles/liberty"
    const val DARK = "https://tiles.openfreemap.org/styles/dark"
    const val FALLBACK = "https://tiles.openfreemap.org/styles/positron"
}

/** What the composable keeps across recompositions for one MapView. */
private class MapHolder {
    var map: MapLibreMap? = null
    var style: Style? = null
    var released = false
    var fittedPlan: String? = null
    var lastFocus: String? = null
    var styleUrl: String? = null
    var locationOn = false
}

/**
 * The route on a MapLibre map: the depot, a line through the stops in order, and numbered pins (the same numbers as
 * the list). One MapView per screen, driven by the screen's lifecycle and destroyed once when it leaves. Layers are
 * added again on every style load (a theme switch loads another style). The location dot shows only when
 * [showLocation] (the permission is granted) and the screen is on.
 */
@Composable
fun RouteMap(
    day: RouteDay,
    focusKey: String?,
    showLocation: Boolean,
    bottomPadding: Dp,
    onPin: (String) -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    if (LocalInspectionMode.current) {
        // Previews and screenshot tests: no GL surface. The list carries the same stops.
        Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer))
        return
    }
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val dark = MaterialTheme.colorScheme.background.luminanceIsDark()
    val c = StockbridgeTheme.colors
    val colors =
        PinColors(
            ink = MaterialTheme.colorScheme.onSurface.toArgb(),
            paper = MaterialTheme.colorScheme.surface.toArgb(),
            next = c.ink.toArgb().takeIf { !dark } ?: MaterialTheme.colorScheme.onSurface.toArgb(),
            selected = c.munim.toArgb(),
            done = c.inkSoft.toArgb(),
            line = c.munim.toArgb()
        )
    val holder = remember { MapHolder() }
    val view =
        remember {
            MapLibre.getInstance(context)
            MapView(context).apply { onCreate(null as Bundle?) }
        }
    val pin by rememberUpdatedState(onPin)
    var styleTick by remember { mutableIntStateOf(0) }
    var failedOver by remember { mutableStateOf(false) }
    val padPx = with(LocalDensity.current) { bottomPadding.toPx() }
    val edgePx = with(LocalDensity.current) { StockbridgeTheme.spacing.xxl.toPx() }
    val touchPx = with(LocalDensity.current) { StockbridgeTheme.spacing.touchTarget.toPx() }

    DisposableEffect(lifecycle, view) {
        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> view.onStart()
                    Lifecycle.Event.ON_RESUME -> view.onResume()
                    Lifecycle.Event.ON_PAUSE -> view.onPause()
                    Lifecycle.Event.ON_STOP -> view.onStop()
                    else -> Unit
                }
            }
        val memory =
            object : ComponentCallbacks2 {
                override fun onConfigurationChanged(newConfig: Configuration) = Unit

                @Deprecated("Deprecated in Java")
                override fun onLowMemory() = view.onLowMemory()

                override fun onTrimMemory(level: Int) = Unit
            }
        context.registerComponentCallbacks(memory)
        lifecycle.addObserver(observer)
        view.getMapAsync { map ->
            if (holder.released) return@getMapAsync
            holder.map = map
            map.uiSettings.isRotateGesturesEnabled = false
            map.uiSettings.isTiltGesturesEnabled = false
            map.addOnMapClickListener { point ->
                // A finger, not a pixel: look for a pin in a touch-target square around the tap.
                val screen = map.projection.toScreenLocation(point)
                val half = touchPx / 2
                val box = RectF(screen.x - half, screen.y - half, screen.x + half, screen.y + half)
                // The pin nearest the finger wins, so a near neighbour never steals a direct tap.
                val hit = map.queryRenderedFeatures(box, PINS, LABELS).mapNotNull { f ->
                    val key = f.getStringProperty(MapFeatures.PROP_KEY) ?: return@mapNotNull null
                    val at = f.geometry() as? Point ?: return@mapNotNull null
                    val s = map.projection.toScreenLocation(LatLng(at.latitude(), at.longitude()))
                    key to hypot(s.x - screen.x, s.y - screen.y)
                }.minByOrNull { it.second }?.first
                hit?.let { pin(it) }
                hit != null
            }
            styleTick++
        }
        view.addOnDidFailLoadingMapListener {
            // The chosen style did not load (provider down, or the dark style missing): try the plain one once.
            if (!holder.released && !failedOver) {
                failedOver = true
                styleTick++
            }
        }
        onDispose {
            holder.released = true
            lifecycle.removeObserver(observer)
            context.unregisterComponentCallbacks(memory)
            holder.map?.locationComponent?.takeIf { it.isLocationComponentActivated }?.let {
                @SuppressLint("MissingPermission")
                it.isLocationComponentEnabled = false
            }
            holder.map = null
            holder.style = null
            view.onPause()
            view.onStop()
            view.onDestroy()
        }
    }

    // Load the style for the theme; on each load add the sources and layers again.
    LaunchedEffect(styleTick, dark) {
        val map = holder.map ?: return@LaunchedEffect
        val url = if (failedOver) {
            Tiles.FALLBACK
        } else if (dark) {
            Tiles.DARK
        } else {
            Tiles.LIGHT
        }
        if (holder.styleUrl == url && holder.style != null) return@LaunchedEffect
        holder.styleUrl = url
        holder.style = null
        holder.locationOn = false
        map.setStyle(Style.Builder().fromUri(url)) { style ->
            if (holder.released || holder.styleUrl != url) return@setStyle
            addLayers(style, colors)
            holder.style = style
            styleTick++
        }
    }

    // Data, selection and camera follow the day.
    LaunchedEffect(styleTick, day, focusKey, colors) {
        val map = holder.map ?: return@LaunchedEffect
        val style = holder.style?.takeIf { it.isFullyLoaded } ?: return@LaunchedEffect
        restyle(style, colors)
        style.getSourceAs<GeoJsonSource>(SRC_PINS)?.setGeoJson(MapFeatures.pins(day, focusKey))
        style.getSourceAs<GeoJsonSource>(SRC_LINE)?.setGeoJson(MapFeatures.line(day))
        style.getSourceAs<GeoJsonSource>(SRC_DEPOT)?.setGeoJson(MapFeatures.depot(day))
        if (holder.fittedPlan != day.planId) {
            holder.fittedPlan = day.planId
            holder.lastFocus = focusKey
            fit(map, day, edgePx, padPx)
        } else if (focusKey != holder.lastFocus) {
            holder.lastFocus = focusKey
            day.visit(focusKey ?: "")?.let { v ->
                map.easeCamera(CameraUpdateFactory.newLatLngPadding(LatLng(v.lat, v.lng), 0.0, 0.0, 0.0, padPx.toDouble()), CAMERA_MS)
            }
        }
    }

    // The location dot: only with permission, only while this screen is shown.
    LaunchedEffect(styleTick, showLocation) {
        val map = holder.map ?: return@LaunchedEffect
        val style = holder.style?.takeIf { it.isFullyLoaded } ?: return@LaunchedEffect
        enableLocation(context, map, style, showLocation, holder)
    }

    AndroidView(factory = { view }, modifier = modifier.fillMaxSize().semantics { this.contentDescription = contentDescription })
}

@SuppressLint("MissingPermission")
private fun enableLocation(context: android.content.Context, map: MapLibreMap, style: Style, on: Boolean, holder: MapHolder) {
    val lc = map.locationComponent
    if (on) {
        if (!holder.locationOn) {
            lc.activateLocationComponent(LocationComponentActivationOptions.builder(context, style).useDefaultLocationEngine(true).build())
            holder.locationOn = true
        }
        lc.isLocationComponentEnabled = true
        lc.cameraMode = CameraMode.NONE
        lc.renderMode = RenderMode.NORMAL
    } else if (lc.isLocationComponentActivated) {
        lc.isLocationComponentEnabled = false
    }
}

private fun fit(map: MapLibreMap, day: RouteDay, edge: Float, bottom: Float) {
    val points = MapFeatures.bounds(day).filter { (lat, lng) -> lat != 0.0 || lng != 0.0 }
    when {
        points.isEmpty() -> Unit

        points.size == 1 -> map.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(points[0].first, points[0].second), SINGLE_ZOOM))

        else -> {
            val bounds = LatLngBounds.Builder().apply { points.forEach { include(LatLng(it.first, it.second)) } }.build()
            map.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, edge.toInt(), edge.toInt(), edge.toInt(), (bottom + edge).toInt()))
        }
    }
}

private fun addLayers(style: Style, colors: PinColors) {
    style.addSource(GeoJsonSource(SRC_LINE, MapFeatures.EMPTY))
    style.addSource(GeoJsonSource(SRC_DEPOT, MapFeatures.EMPTY))
    style.addSource(GeoJsonSource(SRC_PINS, MapFeatures.EMPTY))
    style.addLayer(
        LineLayer(LINE, SRC_LINE).withProperties(
            PropertyFactory.lineWidth(LINE_WIDTH),
            PropertyFactory.lineDasharray(arrayOf(DASH, GAP)),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND)
        )
    )
    style.addLayer(
        CircleLayer(DEPOT, SRC_DEPOT).withProperties(PropertyFactory.circleRadius(DEPOT_RADIUS), PropertyFactory.circleStrokeWidth(STROKE))
    )
    style.addLayer(CircleLayer(PINS, SRC_PINS).withProperties(PropertyFactory.circleStrokeWidth(STROKE)))
    style.addLayer(
        SymbolLayer(LABELS, SRC_PINS).withProperties(
            PropertyFactory.textField(Expression.get(MapFeatures.PROP_LABEL)),
            PropertyFactory.textFont(arrayOf(FONT)),
            PropertyFactory.textSize(LABEL_SIZE),
            PropertyFactory.textAllowOverlap(true),
            PropertyFactory.textIgnorePlacement(true)
        )
    )
    restyle(style, colors)
}

/** Colours by pin state, from the theme (re-applied when the theme changes without a new style). */
private fun restyle(style: Style, c: PinColors) {
    val state = Expression.get(MapFeatures.PROP_STATE)
    style.getLayerAs<LineLayer>(LINE)?.setProperties(PropertyFactory.lineColor(c.line))
    style.getLayerAs<CircleLayer>(DEPOT)?.setProperties(PropertyFactory.circleColor(c.paper), PropertyFactory.circleStrokeColor(c.ink))
    style.getLayerAs<CircleLayer>(PINS)?.setProperties(
        PropertyFactory.circleRadius(
            Expression.match(state, Expression.literal(PIN_RADIUS), Expression.stop(MapFeatures.STATE_SELECTED, PIN_RADIUS_SELECTED))
        ),
        PropertyFactory.circleColor(
            Expression.match(
                state,
                Expression.color(c.paper),
                Expression.stop(MapFeatures.STATE_NEXT, Expression.color(c.next)),
                Expression.stop(MapFeatures.STATE_SELECTED, Expression.color(c.selected)),
                Expression.stop(MapFeatures.STATE_DONE, Expression.color(c.paper))
            )
        ),
        PropertyFactory.circleStrokeColor(
            Expression.match(state, Expression.color(c.ink), Expression.stop(MapFeatures.STATE_DONE, Expression.color(c.done)))
        )
    )
    style.getLayerAs<SymbolLayer>(LABELS)?.setProperties(
        PropertyFactory.textColor(
            Expression.match(
                state,
                Expression.color(c.ink),
                Expression.stop(MapFeatures.STATE_NEXT, Expression.color(c.paper)),
                Expression.stop(MapFeatures.STATE_SELECTED, Expression.color(c.paper)),
                Expression.stop(MapFeatures.STATE_DONE, Expression.color(c.done))
            )
        )
    )
}

private fun androidx.compose.ui.graphics.Color.luminanceIsDark(): Boolean = (0.299f * red + 0.587f * green + 0.114f * blue) < HALF

private const val SRC_PINS = "sb-pins"
private const val SRC_LINE = "sb-line"
private const val SRC_DEPOT = "sb-depot"
private const val PINS = "sb-pins-circle"
private const val LABELS = "sb-pins-label"
private const val LINE = "sb-line-layer"
private const val DEPOT = "sb-depot-circle"
private const val FONT = "Noto Sans Bold"
private const val PIN_RADIUS = 14f
private const val PIN_RADIUS_SELECTED = 18f
private const val DEPOT_RADIUS = 8f
private const val STROKE = 2.5f
private const val LINE_WIDTH = 3f
private const val DASH = 1.5f
private const val GAP = 1.5f
private const val LABEL_SIZE = 15f
private const val SINGLE_ZOOM = 14.0
private const val CAMERA_MS = 450
private const val HALF = 0.5f
