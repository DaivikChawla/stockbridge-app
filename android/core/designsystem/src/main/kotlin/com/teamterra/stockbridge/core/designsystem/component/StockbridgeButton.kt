package com.teamterra.stockbridge.core.designsystem.component

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonShapes
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextDecoration
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeShapeTokens
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme

/**
 * One filled button per screen; tonal for equal answers; outlined for anything that changes or discards the owner's work
 * (Clear bill, Stop, Undo, Next customer); text only for small secondary actions (Cancel, Retry, Later).
 */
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
    val sized = modifier.heightIn(min = StockbridgeTheme.spacing.touchTarget)
    when (kind) {
        ButtonKind.Filled ->
            Button(
                onClick = click,
                shapes = shapes,
                modifier = sized,
                enabled = enabled,
                colors = ButtonDefaults.buttonColors(
                    disabledContainerColor = StockbridgeTheme.colors.card,
                    disabledContentColor = StockbridgeTheme.colors.inkSoft
                )
            ) { Text(text) }

        ButtonKind.Tonal -> FilledTonalButton(onClick = click, shapes = shapes, modifier = sized, enabled = enabled) { Text(text) }

        // A solid card fill, so the ledger's lines never show through the button (Amogh's phone test, task 32c).
        ButtonKind.Outlined ->
            OutlinedButton(onClick = click, shapes = shapes, modifier = sized, enabled = enabled, colors = outlinedOnPaper()) { Text(text) }

        // Underlined, like a word marked in the ledger, so a bare label still reads as something to tap (S24 test, p48).
        // No colour on the Text: TextButton's own content colour keeps the faded disabled state.
        ButtonKind.Text ->
            TextButton(onClick = click, shapes = shapes, modifier = sized, enabled = enabled) {
                Text(text, style = MaterialTheme.typography.labelLargeEmphasized.copy(textDecoration = TextDecoration.Underline))
            }
    }
}

/** A stepper's − and + buttons: rounded rectangles that square when pressed, like every button (never a circle). */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
val StepperShapes: androidx.compose.material3.IconButtonShapes
    get() = androidx.compose.material3.IconButtonShapes(StockbridgeShapeTokens.button, StockbridgeShapeTokens.buttonPressed)

/** An outlined button on the ledger page: the theme's card fill and ink, faded when disabled. */
@Composable
private fun outlinedOnPaper() = ButtonDefaults.outlinedButtonColors(
    containerColor = StockbridgeTheme.colors.card,
    contentColor = StockbridgeTheme.colors.ink,
    disabledContainerColor = StockbridgeTheme.colors.card.copy(alpha = DISABLED_FILL_ALPHA),
    disabledContentColor = StockbridgeTheme.colors.ink.copy(alpha = DISABLED_CONTENT_ALPHA)
)

private const val DISABLED_FILL_ALPHA = 0.6f
private const val DISABLED_CONTENT_ALPHA = 0.38f
