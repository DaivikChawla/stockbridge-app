package com.teamterra.stockbridge.feature.counter.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/**
 * The one question on a `needs_answer` bill (backend `checksum._question` and `reconcile_pool`).
 * - [Kind.Pack]: pick one of [options] for [line]; the other lines are in [lines].
 * - [Kind.Confirm]: yes or no on [bill] (the items that add up), with [leftOut] shown.
 */
data class Question(
    val kind: Kind,
    val line: Int?,
    val heard: String?,
    val qty: Int?,
    val options: List<Option>,
    val lines: List<QuestionLine>,
    val paidPaise: Long?,
    val bill: List<BillLine>,
    val leftOut: List<LeftOut>
) {
    enum class Kind { Pack, Confirm }

    data class Option(val itemId: String, val label: String, val pricePaise: Long)

    data class QuestionLine(val qty: Int, val candidates: List<String>, val heard: String?)

    data class BillLine(val itemId: String, val qty: Int, val pricePaise: Long, val label: String?)

    data class LeftOut(val heard: String?, val qty: Int)
}

fun parseQuestion(json: JsonObject): Question? {
    if (json["owner_rejected"].bool() == true) return null
    val kind =
        when (json["kind"].str()) {
            "pack" -> Question.Kind.Pack
            "confirm" -> Question.Kind.Confirm
            else -> return null
        }
    return Question(
        kind = kind,
        line = json["line"].int(),
        heard = json["heard"].str()?.takeIf { it.isNotBlank() },
        qty = json["qty"].int(),
        options =
            json["options"].objects().mapNotNull { o ->
                val id = o["item_id"].str() ?: return@mapNotNull null
                Question.Option(id, o["label"].str() ?: id, o["price"].long() ?: 0)
            },
        lines =
            json["lines"].objects().map { l ->
                Question.QuestionLine(l["qty"].int() ?: 1, l["candidates"].strings(), l["heard"].str()?.takeIf { it.isNotBlank() })
            },
        paidPaise = json["paid"].long(),
        bill =
            json["bill"].objects().mapNotNull { b ->
                val id = b["item_id"].str() ?: return@mapNotNull null
                Question.BillLine(id, b["qty"].int() ?: 1, b["price"].long() ?: 0, b["label"].str())
            },
        leftOut = json["left_out"].objects().map {
            Question.LeftOut(it["heard"].str()?.takeIf { h -> h.isNotBlank() }, it["qty"].int() ?: 1)
        }
    )
}

/** One line of a basket chit. [differs] marks the line that tells two baskets apart (the red-pen highlight). */
data class BasketLine(val itemId: String, val qty: Int, val unitPaise: Long?, val differs: Boolean) {
    val amountPaise: Long? get() = unitPaise?.let { it * qty }
}

/** One possible bill for the payment. [answerItemId] is what a tap on it answers (null for a confirm question). */
data class Basket(val answerItemId: String?, val lines: List<BasketLine>) {
    val totalPaise: Long? get() = if (lines.all { it.amountPaise != null }) lines.sumOf { it.amountPaise ?: 0 } else null
}

/**
 * The baskets to draw for [q], or null when they can't be drawn whole: then the question shows as answer chips.
 * A pack question gives one basket per option, but only when every other line has a single pack.
 */
fun baskets(q: Question, priceOf: (String) -> Long?): List<Basket>? = when (q.kind) {
    Question.Kind.Confirm ->
        listOf(Basket(null, q.bill.map { BasketLine(it.itemId, it.qty, it.pricePaise, differs = false) })).takeIf { q.bill.isNotEmpty() }

    Question.Kind.Pack -> {
        val asked = q.line
        val others = q.lines.withIndex().filter { it.index != asked }
        if (asked == null || asked !in q.lines.indices || q.options.size < 2 || others.any { it.value.candidates.size != 1 }) {
            null
        } else {
            q.options.map { option ->
                Basket(
                    option.itemId,
                    q.lines.mapIndexed { i, l ->
                        if (i == asked) {
                            BasketLine(option.itemId, l.qty, option.pricePaise, differs = true)
                        } else {
                            val id = l.candidates.first()
                            BasketLine(id, l.qty, priceOf(id), differs = false)
                        }
                    }
                )
            }
        }
    }
}

private fun JsonElement?.prim(): JsonPrimitive? = (this as? JsonPrimitive)?.takeIf { this !is JsonNull }

private fun JsonElement?.str(): String? = prim()?.takeIf { it.isString }?.content

private fun JsonElement?.int(): Int? = prim()?.intOrNull

private fun JsonElement?.long(): Long? = prim()?.longOrNull

private fun JsonElement?.bool(): Boolean? = prim()?.booleanOrNull

private fun JsonElement?.objects(): List<JsonObject> = (this as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()

private fun JsonElement?.strings(): List<String> = (this as? JsonArray)?.mapNotNull { it.str() }.orEmpty()
