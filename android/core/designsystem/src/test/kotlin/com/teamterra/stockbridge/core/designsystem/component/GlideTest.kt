package com.teamterra.stockbridge.core.designsystem.component

import com.teamterra.stockbridge.core.designsystem.theme.GlideMotion
import org.junit.Assert.assertEquals
import org.junit.Test

/** Task 32c: which page change plays, and Glide's numbers from the tokens Daivik chose. */
class GlideTest {
    @Test
    fun aPageOpenedOrClosedGlides() {
        assertEquals(PageChange.Glide, pageChange(fromTopLevel = true, toTopLevel = false, jump = false, reduced = false))
        assertEquals(PageChange.Glide, pageChange(fromTopLevel = false, toTopLevel = true, jump = false, reduced = false))
        assertEquals(PageChange.Glide, pageChange(fromTopLevel = false, toTopLevel = false, jump = false, reduced = false))
    }

    @Test
    fun tabsNeverSlideEitherWayRound() {
        assertEquals(PageChange.Tab, pageChange(fromTopLevel = true, toTopLevel = true, jump = false, reduced = false))
    }

    @Test
    fun aNotificationsPageAndReducedMotionSimplyChange() {
        assertEquals(PageChange.Instant, pageChange(fromTopLevel = true, toTopLevel = false, jump = true, reduced = false))
        assertEquals(PageChange.Instant, pageChange(fromTopLevel = true, toTopLevel = true, jump = false, reduced = true))
    }

    @Test
    fun thePageUnderMovesBackByTheTokensShare() {
        assertEquals(302, underShift(1080))
        assertEquals(0, underShift(0))
    }

    @Test
    fun theSpringNeverBounces() {
        assertEquals(1f, GlideMotion.DAMPING_RATIO)
        assertEquals(270f, GlideMotion.STIFFNESS)
    }
}
