package com.teamterra.stockbridge.core.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import com.teamterra.stockbridge.core.designsystem.component.ledgerPaper
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeDarkColorScheme
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeLightColorScheme
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Judge review round 2, S1: on the S24 in dark mode, Stock, Counter and Bills drew black text on the dark ground.
 * Those tabs put their content straight on `ledgerPaper()` with no Surface or Scaffold above it, so a Text with no
 * colour of its own took Compose's default content colour, black. The theme now gives the ground's own ink.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LedgerContentColorTest {
    @get:Rule val compose = createComposeRule()

    private fun inkOnBareLedger(dark: Boolean): Color {
        compose.setContent {
            StockbridgeTheme(darkTheme = dark) {
                Column(Modifier.ledgerPaper(rememberScrollState())) { Text("Maggi 70 g", Modifier.testTag("ink")) }
            }
        }
        val node = compose.onNodeWithTag("ink", useUnmergedTree = true).fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        return layouts.single().layoutInput.style.color
    }

    @Test
    fun darkThemeTextOnTheLedgerIsLight() = assertEquals(StockbridgeDarkColorScheme.onBackground, inkOnBareLedger(dark = true))

    @Test
    fun lightThemeTextOnTheLedgerIsInk() = assertEquals(StockbridgeLightColorScheme.onBackground, inkOnBareLedger(dark = false))
}
