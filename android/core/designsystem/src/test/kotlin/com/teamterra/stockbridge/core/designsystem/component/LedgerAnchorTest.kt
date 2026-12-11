package com.teamterra.stockbridge.core.designsystem.component

import org.junit.Assert.assertEquals
import org.junit.Test

/** Amogh's phone test: the ledger lines stood still while the page scrolled (task 32b). */
class LedgerAnchorTest {
    private val pitch = 32f

    @Test
    fun aShiftIsAlwaysWithinOnePitch() {
        assertEquals(0f, ruleShift(0f, pitch))
        assertEquals(10f, ruleShift(42f, pitch))
        assertEquals(22f, ruleShift(-10f, pitch))
    }

    @Test
    fun atTheTopItIsTheFirstItemsOffset() {
        val a = LedgerAnchor()
        assertEquals(5f, a.step(listOf("a", "b"), intArrayOf(-5, 40), firstIndex = 0, firstOffset = 5, pitch = pitch))
    }

    @Test
    fun itemsOfMixedHeightsMoveTheLinesByTheDistanceScrolled() {
        val a = LedgerAnchor()
        // Rows of 50, 300 and 70 px: whatever their heights, the lines move by what was scrolled (here 120 px).
        a.step(listOf("b", "c", "d"), intArrayOf(-10, 40, 340), firstIndex = 1, firstOffset = 10, pitch = pitch)
        val after = a.step(listOf("c", "d", "e"), intArrayOf(-80, 220, 290), firstIndex = 2, firstOffset = 80, pitch = pitch)
        assertEquals(ruleShift(120f, pitch), after)
    }

    @Test
    fun aRowAddedBelowTheTopDoesNotMoveTheLines() {
        val a = LedgerAnchor()
        val before = a.step(listOf("b", "c"), intArrayOf(-10, 40), firstIndex = 1, firstOffset = 10, pitch = pitch)
        val after = a.step(listOf("b", "new", "c"), intArrayOf(-10, 40, 120), firstIndex = 1, firstOffset = 10, pitch = pitch)
        assertEquals(before, after)
    }

    @Test
    fun aJumpWithNothingInCommonKeepsTheLinesWhereTheyWere() {
        val a = LedgerAnchor()
        val before = a.step(listOf("b", "c"), intArrayOf(-17, 40), firstIndex = 1, firstOffset = 17, pitch = pitch)
        val after = a.step(listOf("x", "y"), intArrayOf(-3, 60), firstIndex = 40, firstOffset = 3, pitch = pitch)
        assertEquals(before, after)
    }
}
