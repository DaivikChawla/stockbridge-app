package com.teamterra.stockbridge.feature.stock

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.model.api.CatalogueItemOut
import com.teamterra.stockbridge.feature.stock.ui.PACK_SEARCH_TAG
import com.teamterra.stockbridge.feature.stock.ui.PackPicker
import com.teamterra.stockbridge.feature.stock.ui.showCaptureSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The pack search on Add stock: tapping it folds the voice and photo cards away so the keyboard hides nothing. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PackSearchTest {
    @get:Rule val compose = createComposeRule()

    private val packs =
        listOf(
            CatalogueItemOut("lays_10", "Lay's", "₹10 pack", "snacks", 1000, 90, emptyList(), emptyMap(), true),
            CatalogueItemOut("amul_butter", "Amul Butter", "100 g", "dairy", 6600, 30, emptyList(), emptyMap(), true)
        )

    @Test
    fun captureCardsHideWhileSearching() {
        assertTrue(showCaptureSection(available = true, rowBack = false, searching = false))
        assertFalse(showCaptureSection(available = true, rowBack = false, searching = true))
        assertFalse(showCaptureSection(available = true, rowBack = true, searching = false))
        assertFalse(showCaptureSection(available = false, rowBack = false, searching = false))
    }

    @Test
    fun tappingSearchReportsSearchingAndFiltersPacks() {
        val searching = mutableListOf<Boolean>()
        compose.setContent {
            StockbridgeTheme {
                PackPicker(packs, Modifier.fillMaxSize(), select = {}, importWorkbook = null, error = null) { searching += it }
            }
        }
        compose.waitForIdle()
        assertEquals(false, searching.last())
        compose.onNodeWithTag(PACK_SEARCH_TAG).performClick()
        compose.waitForIdle()
        assertEquals(true, searching.last())
        compose.onNodeWithTag(PACK_SEARCH_TAG).performTextInput("amul")
        compose.onNodeWithText("Amul Butter", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Lay's", substring = true).assertDoesNotExist()
    }
}
