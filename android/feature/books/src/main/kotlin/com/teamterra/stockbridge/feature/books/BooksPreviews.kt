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
private fun KhataHeardPreview() = StockbridgeTheme {
    KhataScreen(KhataUi(KhataLoad.Ready, Samples.book, voice = Voice.Heard(KhataParsed("Sharma ji", 12000))), NoKhata, {
    }, {}, startOpen = true)
}

@StockbridgePreviews
@Composable
private fun KhataCustomerPreview() =
    StockbridgeTheme { KhataCustomerScreen(CustomerUi("Sharma ji", KhataLoad.Ready, Samples.book, reminded = true), NoCustomer, {}) }

@StockbridgePreviews
@Composable
private fun ReorderPreview() = StockbridgeTheme {
    ReorderScreen(
        ReorderUi(ReorderLoad.Ready, Samples.suggestion, Samples.shop, Order.of(Samples.suggestion, 176000)),
        NoReorder,
        {}
    )
}

@StockbridgePreviews
@Composable
private fun ReorderInsidePreview() = StockbridgeTheme {
    val order = Order.of(Samples.suggestion, 176000).let {
        it.copy(
            qty = mapOf(
                "bournvita_500g" to 4,
                "parle_g_10" to 24,
                "tata_salt_1kg" to 10
            )
        )
    }
    ReorderScreen(ReorderUi(ReorderLoad.Ready, Samples.suggestion, Samples.shop, order), NoReorder, {})
}

@StockbridgePreviews
@Composable
private fun ReorderConfirmPreview() = StockbridgeTheme {
    val order = Order.of(Samples.suggestion, 176000)
    ReorderScreen(ReorderUi(ReorderLoad.Ready, Samples.suggestion, Samples.shop, order, confirmOver = order.overPaise), NoReorder, {})
}

@StockbridgePreviews
@Composable
private fun ReorderSentPreview() = StockbridgeTheme {
    ReorderScreen(
        ReorderUi(
            ReorderLoad.Ready,
            Samples.suggestion,
            Samples.shop,
            Order.of(Samples.suggestion, 176000),
            sent = Samples.suggestion
        ),
        NoReorder,
        {
        }
    )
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
private fun ReportEmptyWeekPreview() = StockbridgeTheme {
    ReportScreen(
        ReportUi(
            ReportLoad.Ready,
            Samples.report.copy(
                bills = 0,
                salesPaise = 0,
                days = Samples.report.days.map {
                    it.copy(salesPaise = 0, bills = 0)
                }
            )
        ),
        {},
        {},
        {}
    )
}

@StockbridgePreviews
@Composable
private fun ReportFailedPreview() = StockbridgeTheme { ReportScreen(ReportUi(ReportLoad.Failed), {}, {}, {}) }
