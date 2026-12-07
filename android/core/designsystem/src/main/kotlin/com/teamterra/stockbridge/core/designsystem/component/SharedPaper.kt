package com.teamterra.stockbridge.core.designsystem.component

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier

/** The app's shared-transition scope (a SharedTransitionLayout around the NavHost); null in previews and tests. */
val LocalSharedTransitionScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

/** The destination's own animated scope (the NavHost's AnimatedContentScope); null outside a NavHost. */
val LocalNavAnimatedScope = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }

/** Namespaced keys, so a bill and a request with the same id never match. */
object SharedKeys {
    fun bill(id: String) = "bill/$id"

    fun offer(id: String) = "offer/$id"

    fun item(id: String) = "item/$id"
}

/**
 * The same piece of paper on two screens (a bill row and the bill, a request card and the offer, a stock row and the
 * item): its bounds move between them with the navigation transition. A no-op when either scope is missing (previews,
 * a deep link straight to the detail) or with reduced motion, so the screen simply changes.
 */
@Composable
fun Modifier.sharedPaper(key: String): Modifier {
    val shared = LocalSharedTransitionScope.current ?: return this
    val animated = LocalNavAnimatedScope.current ?: return this
    if (rememberReducedMotion()) return this
    return with(shared) {
        this@sharedPaper.sharedBounds(rememberSharedContentState(key), animated)
    }
}
