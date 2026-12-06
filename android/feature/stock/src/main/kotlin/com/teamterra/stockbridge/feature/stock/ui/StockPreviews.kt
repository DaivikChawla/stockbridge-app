package com.teamterra.stockbridge.feature.stock.ui

import androidx.compose.runtime.Composable
import com.teamterra.stockbridge.core.designsystem.component.StockbridgePreviews
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.model.api.ShopStockOut
import com.teamterra.stockbridge.core.model.api.StockCountOut
import com.teamterra.stockbridge.core.model.api.StockCountStatus
import com.teamterra.stockbridge.core.model.api.StockItemOut
import com.teamterra.stockbridge.core.model.api.StockLotOut
import com.teamterra.stockbridge.feature.stock.data.CountResult
import com.teamterra.stockbridge.feature.stock.data.StockFilter
import com.teamterra.stockbridge.feature.stock.data.StockLoad
import com.teamterra.stockbridge.feature.stock.data.StockState

/** Board shop-stock's shelf: real packs and MRPs, synthetic sales (labelled). */
private object StockSamples {
    private const val SAVED_AT = 1_796_379_600_000L // Fri 4 Dec 2026, 3:50 pm IST: a fixed time for stable previews

    private fun lot(id: String, code: String, expiry: String, days: Int, qty: Int, fate: String?, unsold: Int? = 0) = StockLotOut(
        lotId = id,
        batchCode = code,
        expiryOn = expiry,
        daysToExpiry = days,
        qty = qty,
        reservedQty = 0,
        version = 1,
        stockChangedAt = "2026-12-04T10:00:00Z",
        fate = fate,
        unsoldAtExpiry = unsold
    )

    val items =
        listOf(
            StockItemOut(
                itemId = "goodday_cashew_75g", name = "Good Day Cashew", pack = "75 g", mrpPaise = 3000, onShelf = 0,
                perDay = 2.1, sold30d = 64, runningLow = true, waitingRequestId = "req-1", waitingRequestKind = "take", lots = emptyList()
            ),
            StockItemOut(
                itemId = "bread_400g", name = "Britannia Bread", pack = "400 g", mrpPaise = 5000, onShelf = 6, perDay = 2.0,
                daysOfCover = 3.0, sold30d = 58, fate = "cutting_close",
                lots = listOf(
                    lot("l1", "BB-1204/A", "2026-12-06", 2, 6, "cutting_close")
                )
            ),
            StockItemOut(
                itemId = "horlicks_500g", name = "Horlicks", pack = "500 g", mrpPaise = 24500, onShelf = 14, perDay = 0.2,
                daysOfCover = 70.0, sold30d = 6, fate = "will_expire",
                lots = listOf(lot("l2", "B2307", "2026-12-31", 27, 14, "will_expire", 9))
            ),
            StockItemOut(
                itemId = "bournvita_500g", name = "Bournvita", pack = "500 g", mrpPaise = 23000, onShelf = 4, perDay = 0.4,
                daysOfCover = 10.0, sold30d = 12, fate = "sells_in_time",
                lots = listOf(
                    lot("l3", "BV-0911", "2026-12-31", 27, 4, "sells_in_time")
                )
            ),
            StockItemOut(
                itemId = "parle_g_10", name = "Parle-G", pack = "₹10", mrpPaise = 1000, onShelf = 24, perDay = 3.0, daysOfCover = 8.0,
                sold30d = 90, fate = "sells_in_time", lots = listOf(lot("l4", "PG-2211", "2027-02-09", 67, 24, "sells_in_time"))
            )
        )

    val state =
        StockState(
            shopId = "shop-1",
            role = "shop_owner",
            load = StockLoad.Ready,
            stock = ShopStockOut(shopId = "shop-1", today = "2026-12-04", synthetic = true, leadDays = 2, items = items),
            savedAt = SAVED_AT
        )

    val who = Who(shopName = "Sri Sai Super Mart")
}

@StockbridgePreviews
@Composable
private fun StockPreview() {
    StockbridgeTheme { StockContent(StockUi(StockSamples.state, who = StockSamples.who), {}, {}, {}, {}, {}) }
}

@StockbridgePreviews
@Composable
private fun StockExpiringPreview() {
    StockbridgeTheme { StockContent(StockUi(StockSamples.state, StockFilter.Expiring, StockSamples.who), {}, {}, {}, {}, {}) }
}

@StockbridgePreviews
@Composable
private fun StockStalePreview() {
    StockbridgeTheme { StockContent(StockUi(StockSamples.state.copy(stale = true), who = StockSamples.who), {}, {}, {}, {}, {}) }
}

@StockbridgePreviews
@Composable
private fun StockLoadingPreview() {
    StockbridgeTheme { StockContent(StockUi(StockState(shopId = "shop-1")), {}, {}, {}, {}, {}) }
}

@StockbridgePreviews
@Composable
private fun StockFailedPreview() {
    StockbridgeTheme { StockContent(StockUi(StockState(shopId = "shop-1", load = StockLoad.Failed)), {}, {}, {}, {}, {}) }
}

@StockbridgePreviews
@Composable
private fun StockEmptyPreview() {
    val empty = StockSamples.state.copy(stock = StockSamples.state.stock!!.copy(items = emptyList()))
    StockbridgeTheme { StockContent(StockUi(empty), {}, {}, {}, {}, {}) }
}

@StockbridgePreviews
@Composable
private fun ItemPreview() {
    StockbridgeTheme { StockItemContent(ItemUi(StockSamples.state, "horlicks_500g"), {}, {}, {}) }
}

@StockbridgePreviews
@Composable
private fun ItemOfferPreview() {
    StockbridgeTheme { StockItemContent(ItemUi(StockSamples.state, "goodday_cashew_75g"), {}, {}, {}) }
}

@StockbridgePreviews
@Composable
private fun CheckPreview() {
    val recent =
        listOf(
            StockCountOut("c1", "shop-1", "l2", 12, 14, "2026-12-04T09:00:00Z", StockCountStatus.APPLIED, "u1", "2026-12-04T09:00:00Z"),
            StockCountOut("c2", "shop-1", "l1", 5, 6, "2026-12-04T08:00:00Z", StockCountStatus.FLAGGED, "u1", "2026-12-04T08:10:00Z")
        )
    val ui =
        CheckUi(
            state = StockSamples.state.copy(role = "helper"),
            who = Who(helperOrg = "JanAI Café"),
            selected = "l2",
            counted = 12,
            recent = recent
        )
    StockbridgeTheme { StockCheckContent(ui, {}, {}, { _, _ -> }, {}) }
}

@StockbridgePreviews
@Composable
private fun CheckSavedOfflinePreview() {
    val ui = CheckUi(state = StockSamples.state, selected = "l1", counted = 6, result = CountResult.Saved)
    StockbridgeTheme { StockCheckContent(ui, {}, {}, { _, _ -> }, {}) }
}
