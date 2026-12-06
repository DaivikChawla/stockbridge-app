package com.teamterra.stockbridge.feature.route.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * The map's data as GeoJSON (the MapLibre sources): one numbered point per visit in the planner's order, the depot,
 * and a line through them in the same order. The number on a pin is the number in the list. Pure, so it is tested.
 */
object MapFeatures {
    const val PROP_KEY = "key"
    const val PROP_LABEL = "label"
    const val PROP_STATE = "state"

    /** Pin states the map styles: the stop to go to, one picked in the list, finished, or waiting. */
    const val STATE_NEXT = "next"
    const val STATE_SELECTED = "selected"
    const val STATE_DONE = "done"
    const val STATE_LATER = "later"

    /** A source with nothing in it yet. */
    const val EMPTY = "{\"type\":\"FeatureCollection\",\"features\":[]}"

    fun pins(day: RouteDay, selectedKey: String?): String = collection(
        day.visits.map { v ->
            point(v.lng, v.lat) {
                put(PROP_KEY, v.key)
                put(PROP_LABEL, v.number.toString())
                put(PROP_STATE, stateOf(v, selectedKey))
            }
        }
    )

    fun depot(day: RouteDay): String = collection(listOf(point(day.depotLng, day.depotLat) {}))

    /** Depot, then each stop in order. Straight legs: it shows the order, not the road. */
    fun line(day: RouteDay): String {
        val coords = listOf(day.depotLng to day.depotLat) + day.visits.map { it.lng to it.lat }
        val feature =
            buildJsonObject {
                put("type", "Feature")
                putJsonObject("properties") {}
                putJsonObject("geometry") {
                    put("type", "LineString")
                    put("coordinates", JsonArray(coords.map { pair(it.first, it.second) }))
                }
            }
        return collection(if (coords.size < 2) emptyList() else listOf(feature))
    }

    /** The points the camera fits: the depot and every stop. */
    fun bounds(day: RouteDay): List<Pair<Double, Double>> =
        (listOf(day.depotLat to day.depotLng) + day.visits.map { it.lat to it.lng }).distinct()

    fun stateOf(v: Visit, selectedKey: String?): String = when {
        v.key == selectedKey -> STATE_SELECTED
        v.progress == StopProgress.Done || v.progress == StopProgress.Skipped -> STATE_DONE
        v.progress == StopProgress.Next -> STATE_NEXT
        else -> STATE_LATER
    }

    private fun point(lng: Double, lat: Double, props: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit): JsonObject =
        buildJsonObject {
            put("type", "Feature")
            putJsonObject("properties", props)
            putJsonObject("geometry") {
                put("type", "Point")
                put("coordinates", pair(lng, lat))
            }
        }

    private fun pair(lng: Double, lat: Double) = buildJsonArray {
        add(kotlinx.serialization.json.JsonPrimitive(lng))
        add(kotlinx.serialization.json.JsonPrimitive(lat))
    }

    private fun collection(features: List<JsonObject>): String = buildJsonObject {
        put("type", "FeatureCollection")
        putJsonArray("features") { features.forEach { add(it) } }
    }.toString()
}
