package com.teamterra.stockbridge.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.teamterra.stockbridge.core.designsystem.theme.PaperMotion
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeShapeTokens
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTextRoles
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** What a stamp says, which sets its ink: green for yes and paid, haldi (dashed) for waiting, munim red for refused. */
enum class StampTone { Yes, Waiting, Refused }

/**
 * The rubber stamp (design v2): a state, never decoration. When [land] is true it lands once: scale 1.8 to 1 with a
 * small overshoot on the expressive spatial spring, rotated -14 degrees, with the confirm haptic. With reduced
 * motion it simply appears (the haptic still fires).
 */
@Composable
fun RubberStamp(text: String, tone: StampTone, modifier: Modifier = Modifier, land: Boolean = false) {
    val colors = StockbridgeTheme.colors
    val ink: Color =
        when (tone) {
            StampTone.Yes -> colors.stamp
            StampTone.Waiting -> colors.haldi
            StampTone.Refused -> colors.munim
        }
    val reduced = rememberReducedMotion()
    val animate = land && !reduced
    val scale = remember { Animatable(if (animate) PaperMotion.STAMP_FROM_SCALE else 1f) }
    val alpha = remember { Animatable(if (animate) 0f else 1f) }
    val haptics = LocalHapticFeedback.current
    val spatial = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val effects = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    if (land) {
        LaunchedEffect(Unit) {
            if (animate) {
                alpha.animateTo(1f, effects)
                scale.animateTo(1f, spatial)
            }
            // The confirm haptic is not motion: it lands with reduced motion too (task 24c).
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        }
    }
    val stroke = 3.dp
    val dashed = tone == StampTone.Waiting
    Box(
        modifier =
            modifier
                .semantics { contentDescription = text }
                .rotatedBounds(PaperMotion.STAMP_ROTATE_DEG)
                .graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
                    this.alpha = alpha.value
                    rotationZ = PaperMotion.STAMP_ROTATE_DEG
                }.then(
                    if (dashed) {
                        Modifier.drawBehind {
                            val width = stroke.toPx()
                            drawRoundRect(
                                color = ink,
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(width * 2),
                                style = Stroke(width = width, pathEffect = PathEffect.dashPathEffect(floatArrayOf(width * 3, width * 2)))
                            )
                        }
                    } else {
                        Modifier.border(stroke, ink, StockbridgeShapeTokens.badge)
                    }
                ).padding(horizontal = StockbridgeTheme.spacing.m, vertical = StockbridgeTheme.spacing.xs)
    ) {
        // Title case, as the system sheet sets it (FINAL_DIRECTION: no upper-case labels).
        Text(text = text, style = StockbridgeTextRoles.stamp, color = ink, maxLines = 1, softWrap = false)
    }
}

/** Reserves the space a rotated stamp really takes, so it never overlaps the row below it. */
private fun Modifier.rotatedBounds(degrees: Float): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    val radians = Math.toRadians(abs(degrees).toDouble())
    val width = (placeable.width * cos(radians) + placeable.height * sin(radians)).roundToInt()
    val height = (placeable.width * sin(radians) + placeable.height * cos(radians)).roundToInt()
    layout(width, height) { placeable.place((width - placeable.width) / 2, (height - placeable.height) / 2) }
}
