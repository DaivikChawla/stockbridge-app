package com.teamterra.stockbridge.feature.counter.ui

import androidx.compose.runtime.Composable
import com.teamterra.stockbridge.core.designsystem.component.StockbridgePreviews
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.model.api.CatalogueItemOut
import com.teamterra.stockbridge.core.model.api.ParsedLineOut
import com.teamterra.stockbridge.core.model.api.SaleLineOut
import com.teamterra.stockbridge.core.model.api.SaleOut
import com.teamterra.stockbridge.feature.counter.data.ManualDraft
import com.teamterra.stockbridge.feature.counter.data.ManualPayment
import com.teamterra.stockbridge.feature.counter.data.ManualSave

/** Bengaluru seed items for Manual mode's previews (MRPs in paise). */
private val manualCatalogue =
    listOf(
        CatalogueItemOut("parle_g_10", "Parle-G", "₹10", "biscuits", 1000, 180, emptyList(), emptyMap(), true),
        CatalogueItemOut("maggi_14", "Maggi", "70 g", "noodles", 1400, 270, emptyList(), emptyMap(), true),
        CatalogueItemOut("lays_10", "Lay's", "₹10", "chips", 1000, 120, emptyList(), emptyMap(), true),
        CatalogueItemOut("surf_10", "Surf Excel", "₹10", "home care", 1000, 720, emptyList(), emptyMap(), true),
        CatalogueItemOut("surf_20", "Surf Excel", "₹20", "home care", 2000, 720, emptyList(), emptyMap(), true),
        CatalogueItemOut("goodday_10", "Good Day", "₹10", "biscuits", 1000, 180, emptyList(), emptyMap(), true),
        CatalogueItemOut("milk_500", "Nandini Milk", "500 ml", "dairy", 2600, 2, emptyList(), emptyMap(), true),
        CatalogueItemOut("tata_salt_1kg", "Tata Salt", "1 kg", "staples", 2800, 720, emptyList(), emptyMap(), true),
        CatalogueItemOut("dettol_75", "Dettol", "75 g", "home care", 4000, 720, emptyList(), emptyMap(), true)
    ).associateBy { it.id }

private object PreviewManual : ManualActions {
    override fun tap(itemId: String) = Unit

    override fun takeOne(itemId: String) = Unit

    override fun setQty(itemId: String, qty: Int) = Unit

    override fun clear() = Unit

    override fun answer(itemId: String) = Unit

    override fun skipAsk() = Unit

    override fun undoAnswer() = Unit

    override fun typeAmount(paise: Long) = Unit

    override fun saveUpi() = Unit

    override fun askCash() = Unit

    override fun confirmCash(khataLabel: String?) = Unit

    override fun backToItems() = Unit

    override fun next() = Unit

    override fun holdStart(hasPermission: Boolean) = Unit

    override fun holdEnd() = Unit
}

private fun manualUi(draft: ManualDraft, step: ManualStep = ManualStep.Building) = ManualUi(
    draft = draft,
    tiles = manualCatalogue.keys.toList(),
    catalogue = manualCatalogue,
    step = step,
    micConsent = true,
    khataNames = listOf("Ramesh", "Lakshmi akka")
)

@Composable
private fun PreviewManualScreen(ui: ManualUi) {
    StockbridgeTheme { ManualContent(ui, PreviewManual, onBack = {}, openBill = {}) }
}

/** Two items tapped, the Google Pay amount already on the counter: Save is the third tap. */
@StockbridgePreviews
@Composable
private fun ManualTilesPreview() {
    PreviewManualScreen(
        manualUi(
            ManualDraft("p", payment = ManualPayment.Waiting("pay-1", 3800, "gpay", simulated = false)).add("maggi_14", 2).add("lays_10")
        )
    )
}

/** "ek surf": the pack is unclear, so the shared one-tap question asks before it joins the bill. */
@StockbridgePreviews
@Composable
private fun ManualUnclearPackPreview() {
    PreviewManualScreen(
        manualUi(ManualDraft("p").add("maggi_14", 2).addSpoken(listOf(ParsedLineOut(1, listOf("surf_10", "surf_20"), "ek surf"))))
    )
}

@StockbridgePreviews
@Composable
private fun ManualCashPreview() {
    PreviewManualScreen(manualUi(ManualDraft("p").add("tata_salt_1kg"), ManualStep.CashConfirm))
}

@StockbridgePreviews
@Composable
private fun ManualSavedPreview() {
    val sale =
        SaleOut(
            id = "s1",
            shopId = "shop-1",
            mode = "manual",
            status = "saved",
            paidPaise = 3800,
            totalPaise = 3800,
            paymentSource = "upi",
            parser = "tiles",
            checksumResult = "match",
            clientCreatedAt = "2026-12-06T05:12:00Z",
            lines = listOf(SaleLineOut("maggi_14", 2, 1400), SaleLineOut("lays_10", 1, 1000))
        )
    PreviewManualScreen(manualUi(ManualDraft("p"), ManualStep.Done(ManualSave.Saved(sale))))
}
