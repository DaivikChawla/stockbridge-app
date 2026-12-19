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
 * - [Kind.Split]: two customers bought same-price items; tap the basket in [splits] that was this customer's
 *   (answered as `basket:<n>`). The words said first are on the left.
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
    val leftOut: List<LeftOut>,
    val splits: List<List<BillLine>> = emptyList()
) {
    enum class Kind { Pack, Confirm, Split }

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
            "split" -> Question.Kind.Split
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
            json["bill"].objects().mapNotNull { it.billLine() },
        leftOut = json["left_out"].objects().map {
            Question.LeftOut(it["heard"].str()?.takeIf { h -> h.isNotBlank() }, it["qty"].int() ?: 1)
        },
        splits = json["baskets"].objects().map { b -> b["bill"].objects().mapNotNull { it.billLine() } }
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
 *
 * A pack question asks about one line, but other lines can be unclear too ("one Good Day and one Surf" for ₹30:
 * Good Day ₹10 with Surf ₹20, or Good Day ₹20 with Surf ₹10). With the amount paid, each option fixes the rest of the
 * bill when exactly one choice of the other lines adds up to it; then that option is a whole basket. Without an amount
 * (cash), every other line must already have one pack.
 */
fun baskets(q: Question, priceOf: (String) -> Long?): List<Basket>? = when (q.kind) {
    Question.Kind.Confirm ->
        listOf(Basket(null, q.bill.map { BasketLine(it.itemId, it.qty, it.pricePaise, differs = false) })).takeIf { q.bill.isNotEmpty() }

    Question.Kind.Pack -> packBaskets(q, priceOf)

    Question.Kind.Split -> splitBaskets(q)
}

/** Split: each basket is a whole bill; an item not in every basket is marked as the difference. */
private fun splitBaskets(q: Question): List<Basket>? {
    if (q.splits.size < 2 || q.splits.any { it.isEmpty() }) return null
    // How many times each (item, qty) line is in every basket: two Lay's lines count twice.
    val counts = q.splits.map { b -> b.groupingBy { it.itemId to it.qty }.eachCount() }
    val everywhere = counts.reduce { a, b -> a.mapValues { (key, n) -> minOf(n, b[key] ?: 0) } }
    return q.splits.mapIndexed { k, bill ->
        val shared = everywhere.toMutableMap()
        Basket(
            "$SPLIT_ANSWER$k",
            bill.map {
                val key = it.itemId to it.qty
                val inAll = (shared[key] ?: 0) > 0
                if (inAll) shared[key] = shared.getValue(key) - 1
                BasketLine(it.itemId, it.qty, it.pricePaise, differs = !inAll)
            }
        )
    }
}

/** What a tap on split basket n answers. */
const val SPLIT_ANSWER = "basket:"

private fun packBaskets(q: Question, priceOf: (String) -> Long?): List<Basket>? {
    val asked = q.line ?: return null
    if (asked !in q.lines.indices || q.options.size < 2) return null
    val others = q.lines.indices.filter { it != asked }
    val baskets =
        q.options.map { option ->
            val choices = pick(q, others, option, priceOf) ?: return null
            Basket(
                option.itemId,
                q.lines.mapIndexed { i, l ->
                    if (i == asked) {
                        BasketLine(option.itemId, l.qty, option.pricePaise, differs = true)
                    } else {
                        val id = choices.getValue(i)
                        BasketLine(id, l.qty, priceOf(id), differs = q.lines[i].candidates.size > 1)
                    }
                }
            )
        }
    return baskets
}

/** The one pack per other line that, with [option], adds up to what was paid; null if none or more than one. */
private fun pick(q: Question, others: List<Int>, option: Question.Option, priceOf: (String) -> Long?): Map<Int, String>? {
    val paid = q.paidPaise
    if (paid == null || others.all { q.lines[it].candidates.size == 1 }) {
        return if (others.all { q.lines[it].candidates.size == 1 }) others.associateWith { q.lines[it].candidates.first() } else null
    }
    val asked = requireNotNull(q.line)
    var fits: Map<Int, String>? = null
    var count = 0
    var tried = 0
    fun walk(k: Int, chosen: Map<Int, String>, total: Long) {
        if (count > 1 || tried > MAX_COMBOS) return
        if (k == others.size) {
            tried++
            if (total == paid) {
                count++
                fits = chosen
            }
            return
        }
        val i = others[k]
        for (id in q.lines[i].candidates) {
            val price = priceOf(id) ?: continue
            walk(k + 1, chosen + (i to id), total + price * q.lines[i].qty)
        }
    }
    walk(0, emptyMap(), option.pricePaise * q.lines[asked].qty)
    return if (count == 1 && tried <= MAX_COMBOS) fits else null
}

private const val MAX_COMBOS = 2_000

private fun JsonObject.billLine(): Question.BillLine? {
    val id = this["item_id"].str() ?: return null
    return Question.BillLine(id, this["qty"].int() ?: 1, this["price"].long() ?: 0, this["label"].str())
}

private fun JsonElement?.prim(): JsonPrimitive? = (this as? JsonPrimitive)?.takeIf { this !is JsonNull }

private fun JsonElement?.str(): String? = prim()?.takeIf { it.isString }?.content

private fun JsonElement?.int(): Int? = prim()?.intOrNull

private fun JsonElement?.long(): Long? = prim()?.longOrNull

private fun JsonElement?.bool(): Boolean? = prim()?.booleanOrNull

private fun JsonElement?.objects(): List<JsonObject> = (this as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()

private fun JsonElement?.strings(): List<String> = (this as? JsonArray)?.mapNotNull { it.str() }.orEmpty()
