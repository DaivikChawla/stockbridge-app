package com.teamterra.stockbridge.feature.route

import com.teamterra.stockbridge.core.model.api.DeliveryDocument
import com.teamterra.stockbridge.core.network.StockbridgeJson
import com.teamterra.stockbridge.feature.route.data.MapFeatures
import com.teamterra.stockbridge.feature.route.data.ReplanNote
import com.teamterra.stockbridge.feature.route.data.ReplanNotes
import com.teamterra.stockbridge.feature.route.data.RouteOrder
import com.teamterra.stockbridge.feature.route.data.StopChange
import com.teamterra.stockbridge.feature.route.data.StopProgress
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RouteOrderTest {
    @Test
    fun stopsAreOrderedBySeqAndNumberedLikeThePins() {
        val shuffled = Plans.plan(stops = Plans.default().reversed())
        val day = RouteOrder.day(shuffled)
        assertEquals(listOf("sharma", "verma", "sethi", "bansal"), day.visits.map { it.shopId })
        assertEquals(listOf(1, 2, 3, 4), day.visits.map { it.number })
        // The numbers follow the order even when the planner's seq has gaps (a stop removed mid-day).
        val gaps = Plans.plan(stops = listOf(Plans.stop(7, "b", "drop", 1), Plans.stop(2, "a", "pick_up", 1)))
        assertEquals(listOf("a" to 1, "b" to 2), RouteOrder.day(gaps).visits.map { it.shopId to it.number })
    }

    @Test
    fun mapPinsCarryTheListNumbersInTheSameOrder() {
        val day = RouteOrder.day(Plans.plan(stops = Plans.default().shuffled(java.util.Random(4))))
        val pins = StockbridgeJson.parseToJsonElement(
            MapFeatures.pins(day, selectedKey = "verma:pick_up")
        ).jsonObject["features"]!!.jsonArray
        val labels = pins.map { (it.jsonObject["properties"] as JsonObject)[MapFeatures.PROP_LABEL]!!.jsonPrimitive.content }
        assertEquals(listOf("1", "2", "3", "4"), labels)
        val states = pins.map { (it.jsonObject["properties"] as JsonObject)[MapFeatures.PROP_STATE]!!.jsonPrimitive.content }
        assertEquals(listOf(MapFeatures.STATE_NEXT, MapFeatures.STATE_SELECTED, MapFeatures.STATE_LATER, MapFeatures.STATE_LATER), states)
        // The line starts at the depot and visits the stops in order.
        val line = StockbridgeJson.parseToJsonElement(MapFeatures.line(day)).jsonObject["features"]!!.jsonArray[0]
        val coords = (line.jsonObject["geometry"] as JsonObject)["coordinates"] as JsonArray
        assertEquals(5, coords.size)
        assertEquals(day.depotLng, coords[0].jsonArray[0].jsonPrimitive.content.toDouble(), 0.0)
        assertEquals(day.visits.last().lat, coords[4].jsonArray[1].jsonPrimitive.content.toDouble(), 0.0)
    }

    @Test
    fun theNextStopSkipsFinishedOnesAndAllDoneHasNone() {
        val day =
            RouteOrder.day(
                Plans.plan(
                    stops =
                        listOf(
                            Plans.stop(1, "a", "pick_up", 1, status = "done"),
                            Plans.stop(2, "b", "pick_up", 1, status = "skipped"),
                            Plans.stop(3, "c", "drop", 1, status = "retry"),
                            Plans.stop(4, "d", "drop", 1)
                        )
                )
            )
        assertEquals(listOf(StopProgress.Done, StopProgress.Skipped, StopProgress.Next, StopProgress.Later), day.visits.map { it.progress })
        assertEquals("c:drop", day.current?.key)
        val done = RouteOrder.day(Plans.plan(stops = listOf(Plans.stop(1, "a", "pick_up", 1, status = "done"))))
        assertNull(done.current)
    }

    @Test
    fun theSummaryCountsUnitsEachWayAndEachPaperOnce() {
        val clearance = DeliveryDocument("d9", "clearance_bill", "CB-9")
        val stops =
            Plans.default() +
                Plans.stop(5, "arora", "pick_up", 5, papers = listOf(clearance)) +
                Plans.stop(6, "kaur", "drop", 5, papers = listOf(clearance))
        val s = RouteOrder.day(Plans.plan(stops = stops)).summary
        assertEquals(6, s.stops)
        assertEquals(3, s.pickUps)
        assertEquals(3, s.drops)
        assertEquals(9 + 19 + 5, s.unitsToPick)
        assertEquals(19 + 9 + 5, s.unitsToDrop)
        assertEquals(4, s.papers)
    }

    @Test
    fun aNewerPlanForTheSameDayMarksNewCountAndMovedVisits() {
        val v1 = Plans.plan(1)
        val v2 =
            Plans.plan(
                2,
                stops =
                    listOf(
                        Plans.stop(1, "sharma", "pick_up", 13, id = "n1"),
                        Plans.stop(2, "sethi", "drop", 19, id = "n2"),
                        Plans.stop(3, "verma", "pick_up", 19, id = "n3"),
                        Plans.stop(4, "school", "drop", 4, id = "n4")
                    )
            )
        val changes = RouteOrder.changes(v1, v2)
        assertEquals(StopChange.Count(9), changes["sharma:pick_up"])
        assertEquals(StopChange.Moved, changes["sethi:drop"])
        assertEquals(StopChange.Moved, changes["verma:pick_up"])
        assertEquals(StopChange.New, changes["school:drop"])
        // A third plan keeps the first "before" number, so the struck number is what the driver last saw on paper.
        val v3 = Plans.plan(3, stops = listOf(Plans.stop(1, "sharma", "pick_up", 11, id = "m1")))
        assertEquals(StopChange.Count(9), RouteOrder.changes(v2, v3, changes)["sharma:pick_up"])
    }

    @Test
    fun anotherDayOrTheFirstPlanIsNotAChange() {
        assertEquals(emptyMap<String, StopChange>(), RouteOrder.changes(null, Plans.plan()))
        assertEquals(emptyMap<String, StopChange>(), RouteOrder.changes(Plans.plan(4), Plans.plan(1, runOn = "2026-12-14")))
    }

    @Test
    fun aFailedLegAndItsOpenTwinGetTheirOwnKeys() {
        // ADR-031: after a failed stop the same shop and action can sit on one day twice, a retry leg and a pending one.
        val v1 =
            Plans.plan(
                1,
                stops = listOf(
                    Plans.stop(1, "sharma", "pick_up", 6, status = "retry", id = "f1"),
                    Plans.stop(2, "sharma", "pick_up", 3, id = "p1")
                )
            )
        val day = RouteOrder.day(v1)
        assertEquals(listOf("sharma:pick_up:retry:move-sharma", "sharma:pick_up"), day.visits.map { it.key })
        assertEquals(day.visits.size, day.visits.map { it.key }.toSet().size)
        // Order swaps in the next version do not swap identities, and only the real change is flagged.
        val v2 =
            Plans.plan(
                2,
                stops = listOf(
                    Plans.stop(1, "sharma", "pick_up", 5, id = "p2"),
                    Plans.stop(2, "sharma", "pick_up", 6, status = "retry", id = "f2")
                )
            )
        val changes = RouteOrder.changes(v1, v2)
        assertEquals(StopChange.Count(3), changes["sharma:pick_up"])
        assertEquals(StopChange.Moved, changes["sharma:pick_up:retry:move-sharma"])
        // Two stops that look the same still get distinct keys.
        val twins = Plans.plan(
            stops = listOf(
                Plans.stop(1, "a", "drop", 1, status = "done", id = "x"),
                Plans.stop(2, "a", "drop", 1, status = "done", id = "y")
            )
        )
        assertEquals(listOf("a:drop:done:move-a", "a:drop:done:move-a#2"), RouteOrder.day(twins).visits.map { it.key })
    }

    @Test
    fun aNewOpenLegNeverTakesOverALoneClosedLegsKey() {
        // A lone retry leg keeps the plain key; when an open leg joins it, the stop screen still follows the retry leg.
        val v1 = Plans.plan(1, stops = listOf(Plans.stop(1, "sharma", "pick_up", 6, status = "retry", id = "f1")))
        val v2 =
            Plans.plan(
                2,
                stops = listOf(
                    Plans.stop(1, "sharma", "pick_up", 6, status = "retry", id = "f2"),
                    Plans.stop(2, "sharma", "pick_up", 3, id = "p2").let {
                        it.copy(items = it.items.map { i -> i.copy(moveId = "move-new") })
                    }
                )
            )
        val opened = RouteOrder.day(v1).visit("sharma:pick_up")!!
        val now = RouteOrder.day(v2).follow(opened.action, opened.moveIds)!!
        assertEquals("f2", now.stopId)
        assertEquals(listOf("move-sharma"), now.items.map { it.moveId })
    }

    @Test
    fun aLegIsFollowedThroughASplitAndItsCountShows() {
        val v1 = Plans.plan(1, stops = listOf(Plans.stop(1, "sharma", "pick_up", 6, id = "a")))
        val opened = RouteOrder.day(v1).visits.single()
        val waiting = Plans.stop(1, "sharma", "pick_up", 6, status = "awaiting_owner", id = "b").copy(counted = mapOf("move-sharma" to 5))
        val day = RouteOrder.day(Plans.plan(2, stops = listOf(waiting)))
        val now = day.follow(opened.action, opened.moveIds)!!
        assertEquals("b", now.stopId)
        assertEquals(true, now.awaitingOwner)
        assertEquals(5, now.countedUnits)
        assertEquals(false, day.finished)
    }

    @Test
    fun aReplanSaysWhatChangedInPlainWords() {
        val old = Plans.plan(1)
        val new =
            Plans.plan(
                2,
                stops = Plans.default().map { if (it.shopId == "bansal") it.copy(items = it.items.map { i -> i.copy(qty = 3) }) else it } +
                    Plans.stop(5, "kaur", "drop", 2)
            )
        val notes = ReplanNotes.between(old, new)
        assertEquals(ReplanNote.Count("Shop bansal", "Horlicks 500 g", 9, 3), notes[0])
        assertEquals(ReplanNote.Added(5, "Shop kaur"), notes[1])
        assertEquals(emptyList<ReplanNote>(), ReplanNotes.between(old, Plans.plan(1, runOn = "2026-12-14")))
    }

    @Test
    fun aStopTheDriverReportedIsOverForTodayNotNextAgain() {
        val failed = Plans.stop(1, "sharma", "pick_up", 6, status = "retry").copy(failReason = "shop_closed")
        val day = RouteOrder.day(Plans.plan(2, stops = listOf(failed, Plans.stop(2, "bansal", "drop", 6))))
        assertEquals(listOf(StopProgress.Retry, StopProgress.Next), day.visits.map { it.progress })
        assertEquals("shop_closed", day.visits[0].failReason)
    }

    @Test
    fun aDropWhosePickUpWasNotDoneIsHeldNotNext() {
        val failed = Plans.stop(1, "sharma", "pick_up", 6, status = "retry").copy(failReason = "shop_closed")
        val drop = Plans.stop(2, "bansal", "drop", 6).let { d -> d.copy(items = d.items.map { it.copy(moveId = failed.items[0].moveId) }) }
        val day = RouteOrder.day(Plans.plan(2, stops = listOf(failed, drop, Plans.stop(3, "kaur", "drop", 2))))
        assertEquals(listOf(StopProgress.Retry, StopProgress.Retry, StopProgress.Next), day.visits.map { it.progress })
        assertEquals("Shop sharma", day.visits[1].heldBy)
    }

    @Test
    fun theDriversOwnConfirmedCountIsNotAReplanNote() {
        val old = Plans.plan(1)
        val new =
            Plans.plan(
                2,
                stops = Plans.default().map {
                    if (it.shopId == "bansal") it.copy(status = "done", items = it.items.map { i -> i.copy(qty = 3) }) else it
                }
            )
        assertEquals(emptyList<ReplanNote>(), ReplanNotes.between(old, new))
    }
}
