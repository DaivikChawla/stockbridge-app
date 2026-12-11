package com.teamterra.stockbridge.core.designsystem.component

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.unveilIn
import androidx.compose.animation.veilOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import com.teamterra.stockbridge.core.designsystem.theme.GlideMotion
import com.teamterra.stockbridge.core.designsystem.theme.PaperMotion
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * How one page change plays (task 32c, Daivik chose Glide on 11 Dec):
 * - [Glide]: the new page slides in from the right over the old one, which moves back under a scrim; back reverses it.
 * - [Tab]: tabs don't slide. The new tab's content fades in and scales up a little; its tab bar stays still.
 * - [Instant]: the page simply changes (reduced motion, or a notification opening its page: no chain of pages).
 */
enum class PageChange { Glide, Tab, Instant }

/** The one rule both apps use. Between two top-level pages it is a tab change, whichever way round. */
fun pageChange(fromTopLevel: Boolean, toTopLevel: Boolean, jump: Boolean, reduced: Boolean): PageChange = when {
    reduced || jump -> PageChange.Instant
    fromTopLevel && toTopLevel -> PageChange.Tab
    else -> PageChange.Glide
}

/**
 * The sides of Glide for a NavHost or an AnimatedContent. A push: [enter] on the new page, [exit] on the page under
 * it. Back: [popEnter] on the page coming back, [popExit] on the page leaving, which stays on top.
 *
 * One critically damped spring moves both pages and the scrim, so they are always at the same point and nothing opens
 * between them. The pages never fade: the scrim is a veil drawn over the page under. Predictive back uses the same
 * moves on a linear timing ([predictiveEnter], [predictiveExit]): the gesture seeks the transition by its progress, and
 * on a spring the page would run ahead of the finger.
 */
class GlideTransitions(
    val enter: EnterTransition,
    val exit: ExitTransition,
    val popEnter: EnterTransition,
    val popExit: ExitTransition,
    val predictiveEnter: EnterTransition,
    val predictiveExit: ExitTransition
) {
    companion object {
        val None =
            GlideTransitions(
                EnterTransition.None,
                ExitTransition.None,
                EnterTransition.None,
                ExitTransition.None,
                EnterTransition.None,
                ExitTransition.None
            )

        fun of(scrim: Color): GlideTransitions {
            val move = glideSpring(IntOffset.VisibilityThreshold)
            val veil = glideSpring<Color>(null)
            val follow = tween<IntOffset>(GlideMotion.PREDICTIVE_BACK_MS, easing = LinearEasing)
            val followVeil = tween<Color>(GlideMotion.PREDICTIVE_BACK_MS, easing = LinearEasing)
            return GlideTransitions(
                enter = slideInHorizontally(move) { it },
                exit = slideOutHorizontally(move) { -underShift(it) } + veilOut(veil, scrim),
                popEnter = slideInHorizontally(move) { -underShift(it) } + unveilIn(veil, scrim),
                popExit = slideOutHorizontally(move) { it },
                predictiveEnter = slideInHorizontally(follow) { -underShift(it) } + unveilIn(followVeil, scrim),
                predictiveExit = slideOutHorizontally(follow) { it }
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

/**
 * Glide's spring. Offsets settle to the pixel ([IntOffset.VisibilityThreshold]): without it the spring runs on to a
 * hundredth of a pixel, about 0.9 s, past onboarding's language change.
 */
internal fun <T> glideSpring(threshold: T?): FiniteAnimationSpec<T> =
    spring(dampingRatio = GlideMotion.DAMPING_RATIO, stiffness = GlideMotion.STIFFNESS, visibilityThreshold = threshold)

/** A page is a solid sheet: whatever its screen draws, nothing under it shows through while it slides. */
@Composable
fun Modifier.solidPage(): Modifier = fillMaxSize().background(MaterialTheme.colorScheme.background)

/**
 * A page that is leaving (popped, or covered by the next one) takes no taps: a second back or a quick tap on its
 * buttons can't act on a page that is already going.
 */
fun Modifier.leavingTakesNoTaps(scope: AnimatedVisibilityScope): Modifier {
    val leaving = scope.transition.targetState != EnterExitState.Visible
    return if (!leaving) {
        this
    } else {
        pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
            }
        }
    }
}

/**
 * How a tab's content arrives when its tab is tapped: it fades in and scales up from a hair smaller
 * ([GlideMotion.TAB_FROM_SCALE]) over [GlideMotion.TAB_FADE_MS]. Part of the page change itself, so the tab left
 * behind stays under it until the fade is done.
 */
class TabArrival(internal val scope: AnimatedVisibilityScope, internal val enter: EnterTransition)

/** The arriving tab's fade, for the part of the page that should fade: its scrolling content, not its header. */
val LocalTabArrival = staticCompositionLocalOf<TabArrival?> { null }

/** The fade for a tab page shown in [scope]; null when it arrived any other way ([byTab] false) or with reduced motion. */
fun tabArrival(scope: AnimatedVisibilityScope, byTab: Boolean, reduced: Boolean): TabArrival? = if (!byTab || reduced) {
    null
} else {
    val time = tween<Float>(GlideMotion.TAB_FADE_MS, easing = EaseOut)
    TabArrival(scope, fadeIn(time) + scaleIn(time, initialScale = GlideMotion.TAB_FROM_SCALE))
}

/**
 * Put on a tab's scrolling content: it fades in when its tab is tapped, while its header and the tab bar stay still.
 * Drawn in a layer, so it never recomposes the page.
 */
@Composable
fun Modifier.tabContent(): Modifier {
    val arrival = LocalTabArrival.current ?: return this
    return with(arrival.scope) { this@tabContent.animateEnterExit(enter = arrival.enter, exit = ExitTransition.None) }
}

/** CSS ease-out, as in the preview Daivik chose. */
private val EaseOut = CubicBezierEasing(0f, 0f, EASE_OUT_X2, 1f)
private const val EASE_OUT_X2 = 0.58f

/**
 * A tappable card, row or button sinks a little while pressed ([GlideMotion.PRESS_SCALE], over
 * [PaperMotion.PRESS_MS]). Pass the same [interactionSource] the clickable uses. Presses are followed in an effect and
 * the scale is read in the layer only: a press never recomposes anything. Reduced motion: no scaling.
 */
@Composable
fun Modifier.pressScale(interactionSource: InteractionSource): Modifier {
    if (rememberReducedMotion()) return this
    val scale = remember { Animatable(1f) }
    LaunchedEffect(interactionSource) {
        interactionSource.interactions.collect { i ->
            val to =
                when (i) {
                    is PressInteraction.Press -> GlideMotion.PRESS_SCALE
                    is PressInteraction.Release, is PressInteraction.Cancel -> 1f
                    else -> null
                }
            if (to != null) launch { scale.animateTo(to, tween(PaperMotion.PRESS_MS, easing = EaseOut)) }
        }
    }
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

/** A clickable row or card that sinks a little while pressed ([pressScale]), with the usual ripple. */
@Composable
fun Modifier.pressableClick(onClickLabel: String? = null, role: Role? = null, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    return pressScale(source).clickable(source, ripple(), onClickLabel = onClickLabel, role = role, onClick = onClick)
}
