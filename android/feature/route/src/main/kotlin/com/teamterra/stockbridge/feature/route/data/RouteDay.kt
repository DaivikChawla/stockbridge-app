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
 * [key] (`shop_id` + action, unique per day: see [RouteOrder.keys]) in the list and on the map; [stopId] is the
 * latest row, for the hand-over. The stop screen follows its **leg** ([action] + [moveIds], see [RouteDay.follow]),
 * so a split, a merge or a status change never shows another leg.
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
    val change: StopChange? = null,
    val awaitingOwner: Boolean = false,
    /** The count waiting for the owner here: the code the owner reads out answers this count only. */
    val submissionId: String? = null,
    val failReason: String? = null,
    /** A drop whose pick-up (at this shop) was reported not done today: nothing to drop until the owners agree a new day. */
    val heldBy: String? = null
) {
    val units: Int get() = items.sumOf { it.qty }

    val moveIds: Set<String> get() = items.map { it.moveId }.toSet()

    /** The units counted, while the count waits for the owner or once it is confirmed. */
    val countedUnits: Int? get() = items.mapNotNull { it.counted }.takeIf { it.size == items.size }?.sum()
}

data class VisitItem(
    val name: String,
    val qty: Int,
    val batchCode: String?,
    val expiryOn: String?,
    val moveId: String = "",
    val counted: Int? = null
)

enum class PaperType { CreditNote, Invoice, ClearanceBill, BrandClaim }

data class Paper(val id: String, val type: PaperType, val number: String, val handedOver: Boolean = false)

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

    /**
     * The visit that now holds this leg: the same action, sharing the most moves (a re-plan can split or merge stops).
     * Null when none of its moves is on the day any more.
     */
    fun follow(action: StopAction, moveIds: Set<String>): Visit? = visits.filter { it.action == action }
        .map { it to it.moveIds.intersect(moveIds).size }
        .filter { it.second > 0 }
        .maxWithOrNull(compareBy<Pair<Visit, Int>> { it.second }.thenBy { it.first.progress != StopProgress.Done })
        ?.first

    /** Every stop is done, failed or skipped: the day is over for the van. */
    val finished: Boolean get() = visits.isNotEmpty() && current == null && visits.none { it.awaitingOwner }

    val changedCount: Int get() = visits.count { it.change != null }
}

/** The rules that turn the server's plan into the day on screen. Pure, so they are unit tested. */
object RouteOrder {
    /** Statuses that still need the van; `retry` is a stop the agent wants tried again today. */
    private val OPEN = setOf("pending", "awaiting_owner", "retry")

    /**
     * Still needs the van today. A `retry` with a reason is a stop the driver reported (shop closed, owner away, count
     * refused): its owners are asked about the next van (task c3), so it is over for today, never "next" again.
     */
    private fun open(s: DeliveryStop) = s.status in OPEN && !(s.status == "retry" && s.failReason != null)

    fun visitKey(shopId: String, action: String): String = "$shopId:$action"

    /**
     * One unique key per stop, in the given order. An open stop (pending or waiting for the owner) is `shop:action`.
     * After a failed stop a day can hold two stops for the same shop and action (the failed leg keeps its state,
     * ADR-031). A closed leg that shares its shop and action adds its status and its moves, so a new open leg never takes
     * over its key (task 26). A counter breaks any tie left.
     */
    fun keys(stops: List<DeliveryStop>): List<String> {
        val count = stops.groupingBy { visitKey(it.shopId, it.action) }.eachCount()
        val used = mutableSetOf<String>()
        return stops.map { s ->
            val base = visitKey(s.shopId, s.action)
            val moves = s.items.map { it.moveId }.sorted().joinToString("+")
            val first = if (count.getValue(base) == 1 || s.status in WAITING) base else "$base:${s.status}:$moves"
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
        // A drop whose every move's pick-up was reported not done has nothing in the van for it today.
        val notPicked =
            sorted
                .filter { it.action == "pick_up" && !open(it) && it.status == "retry" }
                .flatMap { s -> s.items.map { it.moveId to s.shopName } }
                .toMap()
        fun heldBy(s: DeliveryStop): String? =
            if (s.action == "drop" && s.status == "pending" && s.items.isNotEmpty() && s.items.all { it.moveId in notPicked }) {
                notPicked[s.items.first().moveId]
            } else {
                null
            }
        val nextId = sorted.firstOrNull { open(it) && heldBy(it) == null }?.id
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
                    progress = if (heldBy(s) != null) StopProgress.Retry else progress(s, nextId),
                    items = s.items.map { VisitItem(it.name, it.qty, it.batchCode, it.expiryOn, it.moveId, s.counted?.get(it.moveId)) },
                    papers = s.documents.mapNotNull { d -> paperType(d.type)?.let { Paper(d.id, it, d.number, d.handedOver) } },
                    change = changes[key],
                    awaitingOwner = s.status == "awaiting_owner",
                    submissionId = s.submissionId,
                    failReason = s.failReason,
                    heldBy = heldBy(s)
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

/** One plain-words line about what a re-plan changed, built on the phone from the two plans (localised by the UI). */
sealed interface ReplanNote {
    val shopName: String

    data class Added(val number: Int, override val shopName: String) : ReplanNote

    data class Removed(override val shopName: String) : ReplanNote

    data class Count(override val shopName: String, val item: String, val before: Int, val now: Int) : ReplanNote
}

object ReplanNotes {
    private const val MAX = 3

    /** What changed between two versions of the same van day, most telling first, at most three lines. */
    fun between(old: DeliveryPlanOut, new: DeliveryPlanOut): List<ReplanNote> {
        if (old.runOn != new.runOn || old.planId == new.planId) return emptyList()
        val sorted = new.stops.sortedWith(compareBy<DeliveryStop> { it.seq }.thenBy { it.id })
        val oldLegs = old.stops.flatMap { s -> s.items.map { (it.moveId to s.action) to (s to it) } }.toMap()
        val newLegs = sorted.flatMap { s -> s.items.map { (it.moveId to s.action) to (s to it) } }.toMap()
        val counts =
            newLegs.mapNotNull { (leg, now) ->
                val was = oldLegs[leg] ?: return@mapNotNull null
                // A stop already done changed by its own count (the driver's, confirmed): not news from a re-plan.
                if (now.first.status == "done") return@mapNotNull null
                if (was.second.qty ==
                    now.second.qty
                ) {
                    null
                } else {
                    ReplanNote.Count(now.first.shopName, now.second.name, was.second.qty, now.second.qty)
                }
            }
        val oldShops = old.stops.map { it.shopId to it.action }.toSet()
        val added =
            sorted.mapIndexedNotNull { i, s ->
                if ((s.shopId to s.action) in oldShops) null else ReplanNote.Added(i + 1, s.shopName)
            }.distinctBy { it.shopName }
        val newShops = new.stops.map { it.shopId to it.action }.toSet()
        val removed = old.stops.filter {
            (it.shopId to it.action) !in newShops
        }.map { ReplanNote.Removed(it.shopName) }.distinctBy { it.shopName }
        return (counts + added + removed).take(MAX)
    }
}
