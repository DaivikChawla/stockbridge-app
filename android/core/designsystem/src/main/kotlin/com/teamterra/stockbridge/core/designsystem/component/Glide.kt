package com.teamterra.stockbridge.core.designsystem.component

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.unveilIn
import androidx.compose.animation.veilOut
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import com.teamterra.stockbridge.core.designsystem.theme.GlideMotion
import kotlin.math.roundToInt

/**
 * How one page change plays (task 32c, Daivik chose Glide on 11 Dec):
 * - [Glide]: the new page slides in from the right over the old one, which moves back under a scrim; back reverses it.
 * - [Tab]: tabs don't slide. The new tab's content fades in and scales up a little; its tab bar stays still.
 * - [Instant]: the page simply changes (reduced motion, or a notification opening its page: no chain of pages).
 */
enum class PageChange { Glide, Tab, Instant }

/** The one rule both apps use. Between two top-level pages it is a tab change, either way round. */
fun pageChange(fromTopLevel: Boolean, toTopLevel: Boolean, jump: Boolean, reduced: Boolean): PageChange = when {
    reduced || jump -> PageChange.Instant
    fromTopLevel && toTopLevel -> PageChange.Tab
    else -> PageChange.Glide
}

/**
 * The four sides of Glide for a NavHost or an AnimatedContent. A push: [enter] on the new page, [exit] on the page under
 * it. Back: [popEnter] on the page coming back, [popExit] on the page leaving, which stays on top.
 *
 * One critically damped spring moves both pages and the scrim, so they are always at the same point and nothing
 * opens between them. The pages never fade: the scrim is a veil drawn over the page under.
 */
class GlideTransitions(val enter: EnterTransition, val exit: ExitTransition, val popEnter: EnterTransition, val popExit: ExitTransition) {
    companion object {
        val None = GlideTransitions(EnterTransition.None, ExitTransition.None, EnterTransition.None, ExitTransition.None)

        fun of(scrim: Color): GlideTransitions {
            val move = glideSpring(IntOffset.VisibilityThreshold)
            val veil = glideSpring<Color>(null)
            return GlideTransitions(
                enter = slideInHorizontally(move) { it },
                exit = slideOutHorizontally(move) { -underShift(it) } + veilOut(veil, scrim),
                popEnter = slideInHorizontally(move) { -underShift(it) } + unveilIn(veil, scrim),
                popExit = slideOutHorizontally(move) { it }
            )
        }
    }
}

/** Glide from the tokens, or no motion at all when the phone asks for reduced motion. */
@Composable
fun rememberGlide(): GlideTransitions {
    val reduced = rememberReducedMotion()
    val scrim = MaterialTheme.colorScheme.scrim.copy(alpha = GlideMotion.SCRIM_ALPHA)
    return remember(reduced, scrim) { if (reduced) GlideTransitions.None else GlideTransitions.of(scrim) }
}

/** How far the page under moves left, in pixels, for a page [width] pixels wide. */
fun underShift(width: Int): Int = (width * GlideMotion.UNDER_SHIFT).roundToInt()

private fun <T> glideSpring(threshold: T?): FiniteAnimationSpec<T> =
    spring(dampingRatio = GlideMotion.DAMPING_RATIO, stiffness = GlideMotion.STIFFNESS, visibilityThreshold = threshold)

/** A page is a solid sheet: whatever its screen draws, nothing under it shows through while it slides. */
@Composable
fun Modifier.solidPage(): Modifier = fillMaxSize().background(MaterialTheme.colorScheme.background)

/**
 * A tab's content arriving by a tab tap: it fades in and scales up from a hair smaller ([GlideMotion.TAB_FROM_SCALE]).
 * Only the content: the tab bar beside it stays still. Read in the layer, so it never recomposes the page.
 */
@Composable
fun Modifier.tabArrival(byTab: Boolean): Modifier {
    val reduced = rememberReducedMotion()
    val shown = remember { Animatable(if (byTab && !reduced) 0f else 1f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, tween(GlideMotion.TAB_FADE_MS, easing = TabEase)) }
    return graphicsLayer {
        val p = shown.value
        alpha = p
        val s = GlideMotion.TAB_FROM_SCALE + (1f - GlideMotion.TAB_FROM_SCALE) * p
        scaleX = s
        scaleY = s
    }
}

/** CSS ease-out, as in the preview Daivik chose. */
private val TabEase = CubicBezierEasing(0f, 0f, EASE_OUT_X2, 1f)
private const val EASE_OUT_X2 = 0.58f

/**
 * A tappable card, row or button sinks a little while pressed ([GlideMotion.PRESS_SCALE]). Pass the same
 * [interactionSource] the clickable uses. The scale is read in the layer only, so a press redraws and never recomposes
 * the content; reduced motion: no scaling.
 */
@Composable
fun Modifier.pressScale(interactionSource: InteractionSource): Modifier {
    if (rememberReducedMotion()) return this
    val pressed by interactionSource.collectIsPressedAsState()
    val scale = remember { Animatable(1f) }
    LaunchedEffect(pressed) {
        scale.animateTo(if (pressed) GlideMotion.PRESS_SCALE else 1f, tween(GlideMotion.PRESS_MS, easing = TabEase))
    }
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

