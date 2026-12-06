package com.teamterra.stockbridge.feature.counter

import com.teamterra.stockbridge.core.model.api.CounterLineOut
import com.teamterra.stockbridge.core.model.api.CounterOut
import com.teamterra.stockbridge.core.model.api.HeardOut
import com.teamterra.stockbridge.core.model.api.PaymentOut
import com.teamterra.stockbridge.core.model.api.SaleLineOut
import com.teamterra.stockbridge.core.model.api.SaleOut
import com.teamterra.stockbridge.core.network.StockbridgeJson
import com.teamterra.stockbridge.feature.counter.data.PaymentView
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** Bengaluru seed items (Sri Sai Super Mart's counter): prices in paise, as the API sends them. */
object Samples {
    const val SHOP = "shop-1"
    val prices = mapOf("bournvita_500" to 24500L, "tata_salt_1kg" to 2800L, "goodday_20" to 2000L, "parle_g_10" to 1000L)

    /** "one Bournvita, one Tata salt, forty rupees of biscuits": ₹313 fits two baskets. */
    val packQuestion: JsonObject =
        StockbridgeJson.parseToJsonElement(
            """{"kind":"pack","line":2,"heard":"forty rupees of biscuits","qty":null,
               "options":[{"item_id":"goodday_20","label":"Good Day ₹20","price":2000},{"item_id":"parle_g_10","label":"Parle-G","price":1000}],
               "lines":[{"qty":1,"candidates":["bournvita_500"],"heard":"one Bournvita"},
                        {"qty":1,"candidates":["tata_salt_1kg"],"heard":"one Tata salt"},
                        {"qty":2,"candidates":["goodday_20","parle_g_10"],"heard":"biscuits"}],
               "paid":31300}"""
        ).jsonObject

    fun sale(
        status: String,
        question: JsonObject? = null,
        id: String = "sale-1",
        paid: Int? = 31300,
        lines: List<SaleLineOut> = emptyList()
    ) = SaleOut(
        id = id,
        shopId = SHOP,
        mode = "auto",
        status = status,
        paidPaise = paid,
        totalPaise = lines.sumOf { it.qty * it.unitPricePaise },
        paymentSource = "upi",
        parser = "llm",
        checksumResult = status,
        clientCreatedAt = "2026-12-05T10:16:00Z",
        lines = lines,
        question = question
    )

    val savedLines =
        listOf(SaleLineOut("bournvita_500", 1, 24500), SaleLineOut("tata_salt_1kg", 1, 2800), SaleLineOut("goodday_20", 2, 2000))

    fun counter(vararg ids: String) = CounterOut(
        sessionId = "cs-1",
        status = "open",
        lines = ids.mapIndexed { i, id -> CounterLineOut("line-$i", 1, listOf(id), null, "llm", "2026-12-05T10:15:00Z") }
    )

    fun heard(counter: CounterOut, sale: SaleOut? = null) = HeardOut(counter, "llm", sale = sale, timingsMs = emptyMap())

    fun payment(status: String, sale: SaleOut? = null, id: String = "pay-1") =
        PaymentOut(status = status, paymentId = id, amountPaise = 31300, upiApp = "gpay", sale = sale)

    fun view(hash: String = "hash-0000000000000001", at: Long = 1_000_000L) = PaymentView(31300, "gpay", false, at, hash)
}
