package com.teamterra.stockbridge.core.designsystem.component

import androidx.compose.animation.core.AnimationVector2D
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.ui.unit.IntOffset
import com.teamterra.stockbridge.core.designsystem.theme.GlideMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

    /** The full-width slide on a wide phone settles well before onboarding changes the language (700 ms). */
    @Test
    fun aFullSlideSettlesWellBeforeTheLanguageChange() {
        val spring = glideSpring(IntOffset.VisibilityThreshold).vectorize(IntOffset.VectorConverter)
        val wide = 1440f
        val nanos = spring.getDurationNanos(AnimationVector2D(wide, 0f), AnimationVector2D(0f, 0f), AnimationVector2D(0f, 0f))
        val ms = nanos / 1_000_000
        assertTrue("settles in $ms ms", ms < SETTLED_BEFORE_LANGUAGE_MS)
    }

    @Test
    fun theSpringNeverBounces() {
        assertEquals(1f, GlideMotion.DAMPING_RATIO)
        assertEquals(270f, GlideMotion.STIFFNESS)
    }

    private companion object {
        /** Clearly under onboarding's 700 ms wait before it changes the language. */
        const val SETTLED_BEFORE_LANGUAGE_MS = 650L
    }
}
