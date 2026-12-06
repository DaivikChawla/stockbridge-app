package com.teamterra.stockbridge.feature.route.data

import com.teamterra.stockbridge.core.model.api.DeliveryPlanOut
import com.teamterra.stockbridge.core.model.api.DeliveryStop

/** Pick up from a shop (up arrow) or drop at a shop (down arrow). */
enum class StopAction {
    PickUp,
    Drop;

    companion object {
        fun of(wire: String): StopAction = if (wire == "pick_up") PickUp else Drop
    }
}

/** Where a stop stands. [Next] is the first open stop in order; the rest wait as [Later]. */
enum class StopProgress { Done, Next, Later, Retry, Skipped }

/** What changed at a stop while the app was open (the "Changed" and "New" tags). */
sealed interface StopChange {
    data object New : StopChange

    /** The total count changed: [before] is struck through, the new one written beside it. */
    data class Count(val before: Int) : StopChange

    /** Moved in the order, or its lines changed with the same total. */
    data object Moved : StopChange
}

/**
 * A visit to one shop for one action. A re-plan writes new stop rows with new ids, so a visit is known by
 * [key] (`shop_id` + action, unique per day: see [RouteOrder.keys]) on screens, in the list and on the map; [stopId] is the latest row, for task 26's actions.
 */
data class Visit(
    val key: String,
    val stopId: String,
    val number: Int,
    val shopId: String,
    val shopName: String,
    val address: String,
    val lat: Double,
    val lng: Double,
    val action: StopAction,
    val progress: StopProgress,
    val items: List<VisitItem>,
    val papers: List<Paper>,
    val change: StopChange? = null
) {
    val units: Int get() = items.sumOf { it.qty }
}

data class VisitItem(val name: String, val qty: Int, val batchCode: String?, val expiryOn: String?)

enum class PaperType { CreditNote, Invoice, ClearanceBill, BrandClaim }

data class Paper(val id: String, val type: PaperType, val number: String)

/** Today's totals for the summary card. Papers are counted once each, even when both ends of a move get one. */
data class DaySummary(
    val stops: Int,
    val pickUps: Int,
    val drops: Int,
    val unitsToPick: Int,
    val unitsToDrop: Int,
    val papers: Int,
    val done: Int
)

/** The day as the app shows it: visits in the planner's order, numbered 1..n like the map pins. */
data class RouteDay(
    val planId: String,
    val routeId: String,
    val routeName: String,
    val runOn: String,
    val version: Int,
    val depotLat: Double,
    val depotLng: Double,
    val synthetic: Boolean,
    val visits: List<Visit>
) {
    /** The stop to go to now: the first one not finished, or null when every stop is done. */
    val current: Visit? get() = visits.firstOrNull { it.progress == StopProgress.Next }

    val summary: DaySummary
        get() =
            DaySummary(
                stops = visits.size,
                pickUps = visits.count { it.action == StopAction.PickUp },
                drops = visits.count { it.action == StopAction.Drop },
                unitsToPick = visits.filter { it.action == StopAction.PickUp }.sumOf { it.units },
                unitsToDrop = visits.filter { it.action == StopAction.Drop }.sumOf { it.units },
                papers = visits.flatMap { v -> v.papers.map { it.id } }.toSet().size,
                done = visits.count { it.progress == StopProgress.Done || it.progress == StopProgress.Skipped }
            )

    fun visit(key: String): Visit? = visits.firstOrNull { it.key == key }

    val changedCount: Int get() = visits.count { it.change != null }
}

/** The rules that turn the server's plan into the day on screen. Pure, so they are unit tested. */
object RouteOrder {
    /** Statuses that still need the van; `retry` is a stop the agent wants tried again today. */
    private val OPEN = setOf("pending", "awaiting_owner", "retry")

    fun visitKey(shopId: String, action: String): String = "$shopId:$action"

    /**
     * One unique key per stop, in the given order. Usually `shop:action`. After a failed stop a day can hold two
     * stops for the same shop and action (the failed leg keeps its state, ADR-031): the open one keeps the plain key,
     * the other adds its status, and a counter breaks any tie left.
     */
    fun keys(stops: List<DeliveryStop>): List<String> {
        val count = stops.groupingBy { visitKey(it.shopId, it.action) }.eachCount()
        val used = mutableSetOf<String>()
        return stops.map { s ->
            val base = visitKey(s.shopId, s.action)
            val first = if (count.getValue(base) == 1 || s.status in WAITING) base else "$base:${s.status}"
            var key = first
            var n = 2
            while (!used.add(key)) key = "$first#${n++}"
            key
        }
    }

    private val WAITING = setOf("pending", "awaiting_owner")

    /**
     * The plan's stops sorted by `seq` (the server sends them sorted; this does not trust it), numbered 1..n in that
     * order. The first open stop is [StopProgress.Next].
     */
    fun day(plan: DeliveryPlanOut, changes: Map<String, StopChange> = emptyMap()): RouteDay {
        val sorted = plan.stops.sortedWith(compareBy<DeliveryStop> { it.seq }.thenBy { it.id })
        val nextId = sorted.firstOrNull { it.status in OPEN }?.id
        val keys = keys(sorted)
        val visits =
            sorted.mapIndexed { i, s ->
                val key = keys[i]
                Visit(
                    key = key,
                    stopId = s.id,
                    number = i + 1,
                    shopId = s.shopId,
                    shopName = s.shopName,
                    address = s.address,
                    lat = s.lat,
                    lng = s.lng,
                    action = StopAction.of(s.action),
                    progress = progress(s, nextId),
                    items = s.items.map { VisitItem(it.name, it.qty, it.batchCode, it.expiryOn) },
                    papers = s.documents.mapNotNull { d -> paperType(d.type)?.let { Paper(d.id, it, d.number) } },
                    change = changes[key]
                )
            }
        return RouteDay(
            planId = plan.planId,
            routeId = plan.routeId,
            routeName = plan.routeName,
            runOn = plan.runOn,
            version = plan.version,
            depotLat = plan.depotLat,
            depotLng = plan.depotLng,
            synthetic = plan.synthetic,
            visits = visits
        )
    }

    private fun progress(s: DeliveryStop, nextId: String?): StopProgress = when {
        s.status == "done" -> StopProgress.Done
        s.status == "skipped" -> StopProgress.Skipped
        s.id == nextId -> StopProgress.Next
        s.status == "retry" -> StopProgress.Retry
        else -> StopProgress.Later
    }

    private fun paperType(wire: String): PaperType? = when (wire) {
        "credit_note" -> PaperType.CreditNote
        "invoice" -> PaperType.Invoice
        "clearance_bill" -> PaperType.ClearanceBill
        "brand_claim" -> PaperType.BrandClaim
        else -> null
    }

    /**
     * What a newer plan for the same van day changed, by visit: new visits, a different total count, or a new place
     * in the order. Nothing for the first plan seen, or for another day (a new day is not a change).
     */
    fun changes(old: DeliveryPlanOut?, new: DeliveryPlanOut, carried: Map<String, StopChange> = emptyMap()): Map<String, StopChange> {
        if (old == null || old.runOn != new.runOn || old.planId == new.planId) return carried
        val oldSorted = old.stops.sortedWith(compareBy<DeliveryStop> { it.seq }.thenBy { it.id })
        val before = keys(oldSorted).zip(oldSorted).mapIndexed { i, (k, s) -> k to (i to s) }.toMap()
        val out = mutableMapOf<String, StopChange>()
        val newSorted = new.stops.sortedWith(compareBy<DeliveryStop> { it.seq }.thenBy { it.id })
        val newKeys = keys(newSorted)
        newSorted.forEachIndexed { i, s ->
            val key = newKeys[i]
            val was = before[key]
            val change =
                when {
                    was == null -> StopChange.New

                    was.second.items.sumOf { it.qty } != s.items.sumOf { it.qty } ->
                        StopChange.Count((carried[key] as? StopChange.Count)?.before ?: was.second.items.sumOf { it.qty })

                    was.first != i || was.second.items.map { it.moveId to it.qty } != s.items.map { it.moveId to it.qty } ->
                        StopChange.Moved

                    else -> carried[key]
                }
            if (change != null) out[key] = change
        }
        return out
    }
}
