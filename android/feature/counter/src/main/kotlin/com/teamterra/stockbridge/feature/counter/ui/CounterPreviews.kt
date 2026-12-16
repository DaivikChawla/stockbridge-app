package com.teamterra.stockbridge.feature.counter.ui

import androidx.compose.runtime.Composable
import com.teamterra.stockbridge.core.data.onboarding.CounterMode
import com.teamterra.stockbridge.core.designsystem.component.StockbridgePreviews
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.model.api.CatalogueItemOut
import com.teamterra.stockbridge.core.model.api.CounterLineOut
import com.teamterra.stockbridge.core.model.api.CounterOut
import com.teamterra.stockbridge.core.model.api.DemoLineOut
import com.teamterra.stockbridge.core.model.api.PaymentOut
import com.teamterra.stockbridge.core.model.api.SaleLineOut
import com.teamterra.stockbridge.core.model.api.SaleOut
import com.teamterra.stockbridge.core.network.StockbridgeJson
import com.teamterra.stockbridge.feature.counter.data.Chosen
import com.teamterra.stockbridge.feature.counter.data.CounterEvent
import com.teamterra.stockbridge.feature.counter.data.CounterProblem
import com.teamterra.stockbridge.feature.counter.data.CounterShop
import com.teamterra.stockbridge.feature.counter.data.CounterState
import com.teamterra.stockbridge.feature.counter.data.Delivery
import com.teamterra.stockbridge.feature.counter.data.HeardWords
import com.teamterra.stockbridge.feature.counter.data.PaymentView
import com.teamterra.stockbridge.feature.counter.data.reduce
import com.teamterra.stockbridge.feature.counter.speech.EngineLabel
import com.teamterra.stockbridge.feature.counter.speech.ListenStatus
import kotlinx.serialization.json.jsonObject

// Bengaluru seed: Sri Sai Super Mart's counter, prices in paise as the API sends them.
private val previewCatalogue =
    listOf(
        CatalogueItemOut("bournvita_500", "Bournvita", "500 g", "health drinks", 24500, 365, emptyList(), emptyMap(), true),
        CatalogueItemOut("tata_salt_1kg", "Tata Salt", "1 kg", "staples", 2800, 720, emptyList(), emptyMap(), true),
        CatalogueItemOut("goodday_20", "Good Day Cashew", "₹20", "biscuits", 2000, 180, emptyList(), emptyMap(), true),
        CatalogueItemOut("parle_g_10", "Parle-G", "₹10", "biscuits", 1000, 180, emptyList(), emptyMap(), true)
    ).associateBy { it.id }

private val previewQuestion =
    StockbridgeJson.parseToJsonElement(
        """{"kind":"pack","line":2,"heard":"forty rupees of biscuits","options":[{"item_id":"goodday_20","label":"Good Day","price":2000},
           {"item_id":"parle_g_10","label":"Parle-G","price":1000}],"lines":[{"qty":1,"candidates":["bournvita_500"]},
           {"qty":1,"candidates":["tata_salt_1kg"]},{"qty":2,"candidates":["goodday_20","parle_g_10"]}],"paid":31300}"""
    ).jsonObject

private fun previewSale(status: String, lines: List<SaleLineOut> = emptyList(), question: Boolean = false) = SaleOut(
    "sale-1", "shop", "auto", status, 31300,
    lines.sumOf {
        it.qty * it.unitPricePaise
    },
    "upi", "llm", status, "2026-12-05T10:16:00Z", lines,
    if (question) previewQuestion else null
)

private val heardAt = 1_765_000_000_000L
private val previewPayment = PaymentView(31300, "gpay", simulated = true, atMillis = heardAt + 60_000, hash = "preview-hash-0001")

private fun previewState(vararg events: CounterEvent) = (
    listOf<CounterEvent>(
        CounterEvent.WordsHeard(HeardWords("One Bournvita, one Tata salt, and forty rupees of biscuits.", heardAt, "u1", Delivery.Sent))
    ) +
        events
    )
    .fold(CounterState(shopId = "shop"), ::reduce)

private object PreviewActions : CounterActions {
    override fun choose(chosen: Chosen) = Unit

    override fun reopen() = Unit

    override fun answerPayment(yes: Boolean, hash: String) = Unit

    override fun closeCash() = Unit

    override fun nextCustomer() = Unit

    override fun simulatePayment(rupees: String) = Unit

    override fun simulateSale(line: Int, rupees: String) = Unit

    override fun switchToManual() = Unit

    override fun priceOf(itemId: String): Long? = previewCatalogue[itemId]?.mrpPaise?.toLong()
}

@Composable
private fun PreviewCounter(state: CounterState, demo: Boolean = false) {
    StockbridgeTheme {
        CounterContent(
            CounterUi(
                counter = state,
                shop = CounterShop(
                    "Sri Sai Super Mart",
                    previewCatalogue,
                    mapOf(
                        "bournvita_500" to 5,
                        "tata_salt_1kg" to 18,
                        "goodday_20" to 2,
                        "parle_g_10" to 24
                    )
                ),
                listen = ListenStatus.Listening(EngineLabel.OnDevice),
                mode = CounterMode.Auto,
                consentsLoaded = true,
                micConsent = true,
                alertsConsent = true,
                demo = demo,
                demoLines = DemoLines.Loaded(
                    listOf(
                        DemoLineOut(0, "bhaiya teen parle g ek surf dena", 5000),
                        DemoLineOut(2, "do maggi aur ek lays", 3800),
                        DemoLineOut(4, "tata namak ek packet", null)
                    )
                )
            ),
            Gates(),
            ListenControls(),
            PreviewActions,
            CounterNav({}, {}, {})
        )
    }
}

@StockbridgePreviews
@Composable
private fun CounterTwoBasketsPreview() {
    PreviewCounter(
        previewState(
            CounterEvent.PaymentPosted(
                previewPayment,
                PaymentOut("needs_answer", "p1", 31300, "simulated", previewSale("needs_answer", question = true), simulated = true)
            )
        )
    )
}

@StockbridgePreviews
@Composable
private fun CounterSavedPreview() {
    val lines = listOf(SaleLineOut("bournvita_500", 1, 24500), SaleLineOut("tata_salt_1kg", 1, 2800), SaleLineOut("goodday_20", 2, 2000))
    PreviewCounter(
        previewState(
            CounterEvent.PaymentPosted(
                previewPayment,
                PaymentOut("saved", "p1", 31300, "simulated", previewSale("saved", lines), simulated = true)
            )
        )
    )
}

@StockbridgePreviews
@Composable
private fun CounterMismatchPreview() {
    val lines = listOf(SaleLineOut("bournvita_500", 1, 24500), SaleLineOut("tata_salt_1kg", 1, 2800))
    PreviewCounter(
        previewState(
            CounterEvent.PaymentPosted(
                previewPayment,
                PaymentOut("flagged", "p1", 31300, "simulated", previewSale("flagged", lines), simulated = true)
            )
        )
    )
}

@StockbridgePreviews
@Composable
private fun CounterIdlePreview() {
    PreviewCounter(CounterState(shopId = "shop"), demo = true)
}

/** An ongoing Auto bill while the owner is listening, with Clear bill and Paid in cash actions. */
@StockbridgePreviews
@Composable
private fun CounterListeningPreview() {
    val openCounter =
        CounterOut(
            sessionId = "cs-1",
            status = "open",
            lines = listOf(
                CounterLineOut("l-1", 1, listOf("bournvita_500"), "One Bournvita", "llm", "2026-12-05T10:15:30Z"),
                CounterLineOut("l-2", 1, listOf("tata_salt_1kg"), "one Tata salt", "rules", "2026-12-05T10:15:32Z")
            ),
            cashTotalPaise = 27300
        )
    PreviewCounter(previewState(CounterEvent.CounterLoaded(openCounter)))
}

/** A payment alert came while the server couldn't confirm consent: dropped unread, the owner adds the bill in Manual. */
@StockbridgePreviews
@Composable
private fun CounterAlertUncheckedPreview() {
    PreviewCounter(previewState(CounterEvent.Problem(CounterProblem.AlertUnchecked)))
}
