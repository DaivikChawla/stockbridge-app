package com.teamterra.stockbridge.feature.stock

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.model.api.ShopStockOut
import com.teamterra.stockbridge.core.model.api.StockItemOut
import com.teamterra.stockbridge.core.model.api.StockLotOut
import com.teamterra.stockbridge.feature.stock.data.StockLoad
import com.teamterra.stockbridge.feature.stock.data.StockState
import com.teamterra.stockbridge.feature.stock.ui.STOCK_LIST_TAG
import com.teamterra.stockbridge.feature.stock.ui.StockContent
import com.teamterra.stockbridge.feature.stock.ui.StockUi
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Pulling the Stock list down reads the shelf from the server again. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StockRefreshUiTest {
    @get:Rule val compose = createComposeRule()

    private val lot = StockLotOut(
        lotId = "l1",
        batchCode = "B1",
        expiryOn = "2027-06-01",
        daysToExpiry = 160,
        qty = 12,
        reservedQty = 0,
        version = 1,
        stockChangedAt = "2026-12-19T10:00:00Z"
    )
    private val shelf = ShopStockOut(
        shopId = "shop-1",
        today = "2026-12-20",
        synthetic = true,
        leadDays = 2,
        items = listOf(
            StockItemOut(
                itemId = "amul_butter_100",
                name = "Amul Butter",
                pack = "100 g",
                mrpPaise = 6600,
                onShelf = 12,
                runningLow = false,
                lots = listOf(lot)
            )
        )
    )

    @Test
    fun pullingTheListDownReadsTheShelfAgain() {
        var reads = 0
        compose.setContent {
            StockbridgeTheme {
                StockContent(
                    StockUi(StockState(shopId = "shop-1", load = StockLoad.Ready, stock = shelf)),
                    onFilter = {},
                    onRetry = { reads++ },
                    openItem = {},
                    openOffer = {},
                    openCheck = {}
                )
            }
        }
        compose.onNodeWithTag(STOCK_LIST_TAG).performTouchInput { swipeDown(durationMillis = 400) }
        compose.waitForIdle()
        assertEquals(1, reads)
    }
}
