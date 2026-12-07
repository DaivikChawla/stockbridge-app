package com.teamterra.stockbridge.feature.route

import com.teamterra.stockbridge.feature.route.data.HandOver
import com.teamterra.stockbridge.feature.route.data.RouteOrder
import com.teamterra.stockbridge.feature.route.ui.HandOverUi
import com.teamterra.stockbridge.feature.route.ui.StopPhase
import com.teamterra.stockbridge.feature.route.ui.phaseOf
import org.junit.Assert.assertEquals
import org.junit.Test

class HandOverTest {
    private val visit = RouteOrder.day(Plans.plan(1, stops = listOf(Plans.stop(1, "sharma", "pick_up", 6)))).visits.single()

    @Test
    fun aCountSavedOnThePhoneAsksForNoCodeAndNoSecondCount() {
        assertEquals(StopPhase.Count, phaseOf(visit, HandOverUi()))
        assertEquals(StopPhase.Queued, phaseOf(visit, HandOverUi(), queued = true))
        assertEquals(StopPhase.Queued, phaseOf(visit, HandOverUi(result = HandOver.Saved)))
        assertEquals(StopPhase.Waiting, phaseOf(visit.copy(awaitingOwner = true), HandOverUi(), queued = true))
    }

    @Test
    fun aCountTypedBeforeARePlanNeverGoesAboveTheNewNumber() {
        val ui = HandOverUi(counts = mapOf("m" to 6))
        assertEquals(4, ui.count("m", 4))
        assertEquals(3, HandOverUi().count("m", 3))
    }
}
