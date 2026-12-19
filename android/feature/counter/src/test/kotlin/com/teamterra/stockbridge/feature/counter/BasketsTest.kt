package com.teamterra.stockbridge.feature.counter

import com.teamterra.stockbridge.core.network.StockbridgeJson
import com.teamterra.stockbridge.feature.counter.data.Question
import com.teamterra.stockbridge.feature.counter.data.baskets
import com.teamterra.stockbridge.feature.counter.data.parseQuestion
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BasketsTest {
    @Test
    fun aPackQuestionDrawsOneBasketPerOptionWithTheDifferingLineMarked() {
        val q = requireNotNull(parseQuestion(Samples.packQuestion))
        val drawn = requireNotNull(baskets(q, Samples.prices::get))
        assertEquals(listOf("goodday_20", "parle_g_10"), drawn.map { it.answerItemId })
        assertEquals(listOf(24500L + 2800 + 4000, 24500L + 2800 + 2000), drawn.map { it.totalPaise })
        assertEquals(listOf(false, false, true), drawn[0].lines.map { it.differs })
    }

    @Test
    fun theAmountPaidFixesTheOtherUnclearLine() {
        // "one Good Day and one Surf" for ₹30: Good Day ₹10 goes with Surf ₹20, Good Day ₹20 with Surf ₹10.
        val json =
            StockbridgeJson.parseToJsonElement(
                """{"kind":"pack","line":0,"options":[{"item_id":"goodday_10","label":"Good Day","price":1000},{"item_id":"goodday_20","label":"Good Day","price":2000}],
                   "lines":[{"qty":1,"candidates":["goodday_10","goodday_20"]},{"qty":1,"candidates":["surf_10","surf_20"]}],"paid":3000}"""
            ).jsonObject
        val prices = mapOf("goodday_10" to 1000L, "goodday_20" to 2000L, "surf_10" to 1000L, "surf_20" to 2000L)
        val drawn = requireNotNull(baskets(requireNotNull(parseQuestion(json)), prices::get))
        assertEquals(listOf("surf_20", "surf_10"), drawn.map { it.lines[1].itemId })
        assertEquals(listOf(3000L, 3000L), drawn.map { it.totalPaise })
    }

    @Test
    fun noBasketsWhenAnOptionStillLeavesTwoWays() {
        val json =
            StockbridgeJson.parseToJsonElement(
                """{"kind":"pack","line":0,"options":[{"item_id":"surf_10","label":"Surf","price":1000},{"item_id":"surf_20","label":"Surf","price":2000}],
                   "lines":[{"qty":1,"candidates":["surf_10","surf_20"]},{"qty":1,"candidates":["parle_g_10","goodday_10"]}],"paid":3000}"""
            ).jsonObject
        val prices = mapOf("surf_10" to 1000L, "surf_20" to 2000L, "parle_g_10" to 1000L, "goodday_10" to 1000L)
        assertNull(baskets(requireNotNull(parseQuestion(json)), prices::get))
    }

    @Test
    fun aConfirmQuestionDrawsTheBillThatAddsUpAndWhatWasLeftOut() {
        val json =
            StockbridgeJson.parseToJsonElement(
                """{"kind":"confirm","line":null,"heard":"","qty":null,"options":[],
                   "bill":[{"item_id":"tata_salt_1kg","qty":1,"price":2800,"label":"Tata Salt 1 kg"}],
                   "left_out":[{"heard":"one Horlicks","qty":1}],"lines":[{"qty":1,"candidates":["tata_salt_1kg"]}],"paid":2800}"""
            ).jsonObject
        val q = requireNotNull(parseQuestion(json))
        assertEquals(Question.Kind.Confirm, q.kind)
        assertEquals(listOf("one Horlicks"), q.leftOut.map { it.heard })
        assertEquals(2800L, baskets(q, Samples.prices::get)?.single()?.totalPaise)
    }

    @Test
    fun aRejectedConfirmIsNotAQuestion() {
        assertNull(parseQuestion(StockbridgeJson.parseToJsonElement("""{"owner_rejected":true}""").jsonObject))
    }

    @Test
    fun aSplitQuestionDrawsEachWayAsABasketAndAnswersItsNumber() {
        // Two customers, five Rs 10 items, Rs 30 paid: the words said first are basket A.
        val json =
            StockbridgeJson.parseToJsonElement(
                """{"kind":"split","line":null,"heard":"","qty":null,"options":[],"paid":3000,
                   "baskets":[
                     {"used":[0,1],"bill":[{"item_id":"lays_10","qty":2,"price":1000},{"item_id":"kurkure_10","qty":1,"price":1000}]},
                     {"used":[1,2,3],"bill":[{"item_id":"kurkure_10","qty":1,"price":1000},{"item_id":"parle_g_10","qty":1,"price":1000},
                                            {"item_id":"dairymilk_10","qty":1,"price":1000}]}]}"""
            ).jsonObject
        val q = requireNotNull(parseQuestion(json))
        assertEquals(Question.Kind.Split, q.kind)
        val drawn = requireNotNull(baskets(q) { null })
        assertEquals(listOf("basket:0", "basket:1"), drawn.map { it.answerItemId })
        assertEquals(listOf(3000L, 3000L), drawn.map { it.totalPaise })
        assertEquals(listOf(true, false), drawn[0].lines.map { it.differs }) // Kurkure is in both
    }

    @Test
    fun aSplitWithOneBasketIsNotDrawnAsAChoice() {
        val json =
            StockbridgeJson.parseToJsonElement(
                """{"kind":"split","baskets":[{"bill":[{"item_id":"lays_10","qty":1,"price":1000}]}]}"""
            ).jsonObject
        assertNull(baskets(requireNotNull(parseQuestion(json))) { null })
    }

    @Test
    fun twoLinesOfTheSameItemCountTwiceWhenMarkingTheDifference() {
        val json =
            StockbridgeJson.parseToJsonElement(
                """{"kind":"split","baskets":[
                   {"bill":[{"item_id":"lays_10","qty":1,"price":1000},{"item_id":"lays_10","qty":1,"price":1000}]},
                   {"bill":[{"item_id":"lays_10","qty":1,"price":1000},{"item_id":"kurkure_10","qty":1,"price":1000}]}]}"""
            ).jsonObject
        val drawn = requireNotNull(baskets(requireNotNull(parseQuestion(json))) { null })
        assertEquals(listOf(false, true), drawn[0].lines.map { it.differs }) // one Lay's is in both, the second isn't
        assertEquals(listOf(false, true), drawn[1].lines.map { it.differs })
    }
}
