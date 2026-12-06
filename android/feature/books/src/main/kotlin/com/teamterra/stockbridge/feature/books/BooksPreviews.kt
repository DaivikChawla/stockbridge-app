package com.teamterra.stockbridge.feature.books

import androidx.compose.runtime.Composable
import com.teamterra.stockbridge.core.designsystem.component.StockbridgePreviews
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.model.api.KhataBalance
import com.teamterra.stockbridge.core.model.api.KhataBook
import com.teamterra.stockbridge.core.model.api.KhataEntryOut
import com.teamterra.stockbridge.core.model.api.KhataParsed
import com.teamterra.stockbridge.core.model.api.Locale
import com.teamterra.stockbridge.core.model.api.ReorderLine
import com.teamterra.stockbridge.core.model.api.ReorderOut
import com.teamterra.stockbridge.core.model.api.ReportDay
import com.teamterra.stockbridge.core.model.api.ReportItem
import com.teamterra.stockbridge.core.model.api.ReportSaved
import com.teamterra.stockbridge.core.model.api.ReportSuggestion
import com.teamterra.stockbridge.core.model.api.ShopOut
import com.teamterra.stockbridge.core.model.api.WeeklyReportOut
import com.teamterra.stockbridge.feature.books.khata.CustomerActions
import com.teamterra.stockbridge.feature.books.khata.CustomerUi
import com.teamterra.stockbridge.feature.books.khata.KhataActions
import com.teamterra.stockbridge.feature.books.khata.KhataCustomerScreen
import com.teamterra.stockbridge.feature.books.khata.KhataLoad
import com.teamterra.stockbridge.feature.books.khata.KhataScreen
import com.teamterra.stockbridge.feature.books.khata.KhataUi
import com.teamterra.stockbridge.feature.books.khata.Voice
import com.teamterra.stockbridge.feature.books.reorder.Order
import com.teamterra.stockbridge.feature.books.reorder.ReorderActions
import com.teamterra.stockbridge.feature.books.reorder.ReorderLoad
import com.teamterra.stockbridge.feature.books.reorder.ReorderScreen
import com.teamterra.stockbridge.feature.books.reorder.ReorderUi
import com.teamterra.stockbridge.feature.books.report.ReportLoad
import com.teamterra.stockbridge.feature.books.report.ReportScreen
import com.teamterra.stockbridge.feature.books.report.ReportUi

// Sample data for previews and tests: real packs and MRPs; customer names are synthetic.

internal object Samples {
    private fun entry(id: String, label: String, paise: Int, at: String, sale: String? = null, source: String = "tap") =
        KhataEntryOut(id, "shop-1", label, paise, source, at, sale)

    val book =
        KhataBook(
            entries =
                listOf(
                    entry("e5", "Sharma ji", -5000, "2026-12-06T10:15:00Z"),
                    entry("e4", "Sharma ji", 12000, "2026-12-04T09:00:00Z", source = "voice"),
                    entry("e3", "Ramesh", 2800, "2026-12-03T12:30:00Z", sale = "sale-9"),
                    entry("e2", "Lakshmi akka", 45000, "2026-11-28T08:00:00Z"),
                    entry("e1", "Pinky", 3000, "2026-11-30T17:00:00Z")
                ),
            balances =
                listOf(
                    KhataBalance("Lakshmi akka", 45000, "2026-11-28T08:00:00Z"),
                    KhataBalance("Sharma ji", 7000, "2026-12-04T09:00:00Z"),
                    KhataBalance("Pinky", 3000, "2026-11-30T17:00:00Z"),
                    KhataBalance("Ramesh", 2800, "2026-12-03T12:30:00Z")
                ),
            totalDuePaise = 57800
        )

    private fun line(item: String, name: String, qty: Int, price: Int, source: String = "fresh", cover: Double? = 2.5) =
        ReorderLine(item, name, qty, price, qty * price, source, null, cover, "Lasts $cover days at your pace.")

    val suggestion =
        ReorderOut(
            id = "sug-1",
            shopId = "shop-1",
            forOn = "2026-12-10",
            lines =
                listOf(
                    line("bournvita_500g", "Bournvita 500 g", 4, 24000, "take_back", 1.5),
                    line("bournvita_500g", "Bournvita 500 g", 2, 24000, "fresh", 1.5),
                    line("parle_g_10", "Parle-G ₹10", 48, 1000),
                    line("tata_salt_1kg", "Tata Salt 1 kg", 20, 2800, cover = 3.0)
                ),
            budgetLeftPaise = 176000,
            totalPaise = 248000,
            status = "suggested",
            createdAt = "2026-12-07T04:00:00Z"
        )

    val shop =
        ShopOut(
            id = "shop-1", routeId = "r", name = "Sri Sai Super Mart", shopType = "kirana", address = "9th Main, Jayanagar",
            lat = 12.93, lng = 77.58, languages = listOf(Locale.EN), weeklyBudgetPaise = 800000, spentThisWeekPaise = 624000,
            budgetLeftPaise = 176000
        )

    val report =
        WeeklyReportOut(
            shopId = "shop-1", start = "2026-12-01", end = "2026-12-07", synthetic = true, firstWeek = false,
            salesPaise = 4123000, bills = 312, upiPaise = 2860000, cashPaise = 1180000, khataPaise = 83000,
            days =
                listOf(520000, 610000, 480000, 700000, 650000, 590000, 573000).mapIndexed { i, p ->
                    ReportDay("2026-12-0${i + 1}", p, 40 + i)
                },
            top = listOf(ReportItem("parle_g_10", "Parle-G", "₹10", 160, 24), ReportItem("tata_salt_1kg", "Tata Salt", "1 kg", 52, 18)),
            slow = listOf(ReportItem("horlicks_500g", "Horlicks", "500 g", 0, 9)),
            saved =
                listOf(
                    ReportSaved("d1", "credit_note", "Horlicks 500 g", 9, 216000),
                    ReportSaved("d2", "brand_claim", "Britannia Bread 400 g", 12, 40800)
                ),
            savedPaise = 216000, claimedPaise = 40800, tapped = 9, flagged = 2,
            suggestion = ReportSuggestion("order_less", "horlicks_500g", "Horlicks 500 g")
        )
}

private object NoKhata : KhataActions {
    override fun retry() = Unit

    override fun add(label: String, signedPaise: Long) = Unit

    override fun holdStart(hasPermission: Boolean) = Unit

    override fun holdEnd() = Unit

    override fun saveHeard() = Unit

    override fun dismissVoice() = Unit

    override fun savedShown() = Unit
}

private object NoCustomer : CustomerActions {
    override fun retry() = Unit

    override fun gotPaid(paise: Long) = Unit

    override fun remind() = Unit

    override fun savedShown() = Unit
}

private object NoReorder : ReorderActions {
    override fun retry() = Unit

    override fun change(itemId: String, delta: Int) = Unit

    override fun send() = Unit

    override fun askAnyway() = Unit

    override fun confirmAnyway() = Unit

    override fun dismissAnyway() = Unit
}

@StockbridgePreviews
@Composable
private fun KhataListPreview() = StockbridgeTheme { KhataScreen(KhataUi(KhataLoad.Ready, Samples.book), NoKhata, {}, {}) }

@StockbridgePreviews
@Composable
private fun KhataEmptyPreview() =
    StockbridgeTheme { KhataScreen(KhataUi(KhataLoad.Ready, KhataBook(emptyList(), emptyList(), 0)), NoKhata, {}, {}) }

@StockbridgePreviews
@Composable
private fun KhataLoadingPreview() = StockbridgeTheme { KhataScreen(KhataUi(KhataLoad.Loading), NoKhata, {}, {}) }

@StockbridgePreviews
@Composable
private fun KhataNotOursPreview() = StockbridgeTheme { KhataScreen(KhataUi(KhataLoad.NotOurs), NoKhata, {}, {}) }

@StockbridgePreviews
@Composable
private fun KhataHeardPreview() =
    StockbridgeTheme {
        KhataScreen(KhataUi(KhataLoad.Ready, Samples.book, voice = Voice.Heard(KhataParsed("Sharma ji", 12000))), NoKhata, {}, {}, startOpen = true)
    }

@StockbridgePreviews
@Composable
private fun KhataCustomerPreview() =
    StockbridgeTheme { KhataCustomerScreen(CustomerUi("Sharma ji", KhataLoad.Ready, Samples.book, reminded = true), NoCustomer, {}) }

@StockbridgePreviews
@Composable
private fun ReorderPreview() =
    StockbridgeTheme {
        ReorderScreen(
            ReorderUi(ReorderLoad.Ready, Samples.suggestion, Samples.shop, Order.of(Samples.suggestion, 176000)),
            NoReorder,
            {}
        )
    }

@StockbridgePreviews
@Composable
private fun ReorderInsidePreview() =
    StockbridgeTheme {
        val order = Order.of(Samples.suggestion, 176000).let { it.copy(qty = mapOf("bournvita_500g" to 4, "parle_g_10" to 24, "tata_salt_1kg" to 10)) }
        ReorderScreen(ReorderUi(ReorderLoad.Ready, Samples.suggestion, Samples.shop, order), NoReorder, {})
    }

@StockbridgePreviews
@Composable
private fun ReorderConfirmPreview() =
    StockbridgeTheme {
        val order = Order.of(Samples.suggestion, 176000)
        ReorderScreen(ReorderUi(ReorderLoad.Ready, Samples.suggestion, Samples.shop, order, confirmOver = order.overPaise), NoReorder, {})
    }

@StockbridgePreviews
@Composable
private fun ReorderSentPreview() =
    StockbridgeTheme {
        ReorderScreen(ReorderUi(ReorderLoad.Ready, Samples.suggestion, Samples.shop, Order.of(Samples.suggestion, 176000), sent = Samples.suggestion), NoReorder, {})
    }

@StockbridgePreviews
@Composable
private fun ReorderOwnerOnlyPreview() = StockbridgeTheme { ReorderScreen(ReorderUi(ReorderLoad.OwnerOnly), NoReorder, {}) }

@StockbridgePreviews
@Composable
private fun ReportPreview() = StockbridgeTheme { ReportScreen(ReportUi(ReportLoad.Ready, Samples.report), {}, {}, {}) }

@StockbridgePreviews
@Composable
private fun ReportFirstWeekPreview() =
    StockbridgeTheme { ReportScreen(ReportUi(ReportLoad.Ready, Samples.report.copy(firstWeek = true, bills = 0)), {}, {}, {}) }

@StockbridgePreviews
@Composable
private fun ReportEmptyWeekPreview() =
    StockbridgeTheme {
        ReportScreen(
            ReportUi(ReportLoad.Ready, Samples.report.copy(bills = 0, salesPaise = 0, days = Samples.report.days.map { it.copy(salesPaise = 0, bills = 0) })),
            {},
            {},
            {}
        )
    }

@StockbridgePreviews
@Composable
private fun ReportFailedPreview() = StockbridgeTheme { ReportScreen(ReportUi(ReportLoad.Failed), {}, {}, {}) }
