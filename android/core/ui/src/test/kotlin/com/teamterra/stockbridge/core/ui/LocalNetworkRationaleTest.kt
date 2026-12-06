package com.teamterra.stockbridge.core.ui

import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The local-network rationale (#62 review): a rotation while it is open keeps it open and does not count as asked;
 * only the owner's answer does.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LocalNetworkRationaleTest {
    @get:Rule val compose = createComposeRule()

    private fun string(id: Int) = ApplicationProvider.getApplicationContext<android.content.Context>().getString(id)

    @Test
    fun theDialogSurvivesRecreationAndIsNotCountedUntilAnswered() {
        val answers = mutableListOf<Boolean>()
        var asked = false
        val restore = StateRestorationTester(compose)
        restore.setContent {
            StockbridgeTheme {
                LocalNetworkRationale(needed = !asked, key = "http://10.0.2.2:8000") {
                    asked = true
                    answers += it
                }
            }
        }
        compose.onNodeWithText(string(R.string.ui_local_network_why)).assertExists()

        restore.emulateSavedInstanceStateRestore()

        compose.onNodeWithText(string(R.string.ui_local_network_why)).assertExists()
        assertEquals(emptyList<Boolean>(), answers)

        compose.onNodeWithText(string(R.string.ui_local_network_continue)).performClick()
        compose.onNodeWithText(string(R.string.ui_local_network_why)).assertDoesNotExist()
        assertEquals(listOf(true), answers)
    }

    @Test
    fun notNowCountsAsAnsweredWithoutThePrompt() {
        val answers = mutableListOf<Boolean>()
        compose.setContent {
            StockbridgeTheme { LocalNetworkRationale(needed = true, key = "k") { answers += it } }
        }
        compose.onNodeWithText(string(R.string.ui_local_network_not_now)).performClick()
        assertEquals(listOf(false), answers)
    }
}
