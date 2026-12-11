package com.teamterra.stockbridge.core.designsystem.component

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonShapes
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeShapeTokens
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme

/** One filled button per screen; tonal for equal answers; outlined or text for the rest. */
enum class ButtonKind { Filled, Tonal, Outlined, Text }

/**
 * A Stockbridge button: rounded 12 dp at rest, squaring to 6 dp while pressed (M3 Expressive shape morph, never a
 * pill), at least 48 dp tall. [confirms] plays the confirm haptic, for approvals ("Yes, return").
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun StockbridgeButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.Filled,
    enabled: Boolean = true,
    confirms: Boolean = false
) {
    val haptics = LocalHapticFeedback.current
    val click = {
        if (confirms) haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        onClick()
    }
    val shapes = ButtonShapes(shape = StockbridgeShapeTokens.button, pressedShape = StockbridgeShapeTokens.buttonPressed)
    // The same presses square the corners (pressedShape) and sink the button a little (task 32c).
    val source = remember { MutableInteractionSource() }
    val sized = modifier.heightIn(min = StockbridgeTheme.spacing.touchTarget).pressScale(source)
    when (kind) {
        ButtonKind.Filled -> Button(onClick = click, shapes = shapes, modifier = sized, enabled = enabled, interactionSource = source) {
            Text(text)
        }

        ButtonKind.Tonal ->
            FilledTonalButton(onClick = click, shapes = shapes, modifier = sized, enabled = enabled, interactionSource = source) {
                Text(text)
            }

        ButtonKind.Outlined ->
            OutlinedButton(onClick = click, shapes = shapes, modifier = sized, enabled = enabled, interactionSource = source) { Text(text) }

        ButtonKind.Text -> TextButton(onClick = click, shapes = shapes, modifier = sized, enabled = enabled, interactionSource = source) {
            Text(text)
        }
    }
}

/** A stepper's − and + buttons: rounded rectangles that square when pressed, like every button (never a circle). */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
val StepperShapes: androidx.compose.material3.IconButtonShapes
    get() = androidx.compose.material3.IconButtonShapes(StockbridgeShapeTokens.button, StockbridgeShapeTokens.buttonPressed)
