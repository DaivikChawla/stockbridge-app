package com.teamterra.stockbridge.core.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import com.teamterra.stockbridge.core.designsystem.component.AnswerChips
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Amogh's phone test: an answer's words sat high in the chip (task 32b). The chip's minimum height used to stretch
 * the text's own box, which draws its lines from the top. The words' box must be no taller than its lines.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AnswerChipsLayoutTest {
    @get:Rule val compose = createComposeRule()

    private fun check(label: String, fontScale: Float) {
        compose.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale)) {
                StockbridgeTheme { AnswerChips(listOf(label), selected = null, onSelect = {}) }
            }
        }
        val node = compose.onNodeWithTag("answer-0", useUnmergedTree = true).fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        val text = layouts.single()
        val lines = text.getLineBottom(text.lineCount - 1) - text.getLineTop(0)
        assertEquals("$label at ${fontScale}x: the text box is as tall as its lines", lines, text.size.height.toFloat(), 1f)
    }

    @Test
    fun englishAtNormalSize() = check("₹10 pack", 1f)

    @Test
    fun englishAtTwiceTheSize() = check("₹10 pack", 2f)

    @Test
    fun hindiAtNormalSize() = check("₹10 वाला पैक", 1f)

    @Test
    fun hindiAtTwiceTheSize() = check("₹10 वाला पैक", 2f)
}
