package com.teamterra.stockbridge.feature.stock.ui

import com.teamterra.stockbridge.core.model.api.BillPhotoRowOut
import com.teamterra.stockbridge.core.model.api.CatalogueItemOut
import com.teamterra.stockbridge.core.model.api.StockIntakeIn
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.util.UUID

private const val MAX_BILL_QTY = 100_000
private const val MAX_BILL_MONEY_PAISE = 2_000_000_000L
private val billDecimal = Regex("[0-9]+(?:\\.[0-9]{1,2})?")

/**
 * Editable row extracted from a purchase bill photo (p79).
 * Keeps ordered quantity, received quantity, printed MRP, gross purchase cost, and discounts distinct.
 * Never infers expiry dates or treats ordered quantity as received until the owner confirms.
 */
internal data class BillPhotoDraftRow(
    val rowId: String = UUID.randomUUID().toString(),
    val candidates: List<String> = emptyList(),
    val pack: CatalogueItemOut? = null,
    val orderedQty: String = "",
    val receivedQty: String = "",
    val unitKind: String = "packs",
    val mrp: String = "",
    val grossCost: String = "",
    val discountPct: String = "",
    val discountRs: String = "",
    val batch: String = "",
    val expiry: String = "",
    val expiryHint: String? = null,
    val uncertainFields: Set<String> = emptySet(),
    val lineLabel: String = "",
    val idempotencyKey: String = UUID.randomUUID().toString(),
    val sending: Boolean = false,
    val confirmedQty: Int? = null,
    val error: IntakeError? = null
) {
    /** Net purchase cost per pack in paise after applying % and/or ₹ discount (private to the shop). */
    fun netCostPaise(): Int? {
        val gross = parsePaise(grossCost) ?: return null
        var net = BigDecimal.valueOf(gross.toLong())
        val pct = discountPct.trim().toBigDecimalOrNull()
        if (pct != null && pct >= BigDecimal.ZERO && pct <= BigDecimal.valueOf(100)) {
            net = net.multiply(BigDecimal.valueOf(100).subtract(pct)).divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP)
        }
        val flat = parsePaise(discountRs)
        if (flat != null) {
            net = net.subtract(BigDecimal.valueOf(flat.toLong())).max(BigDecimal.ZERO)
        }
        return net.setScale(0, RoundingMode.HALF_UP).toLong().takeIf { it in 0..MAX_BILL_MONEY_PAISE }?.toInt()
    }

    fun netCostText(): String = netCostPaise()?.let(::paiseText).orEmpty()

    fun blockedFields(duplicateInvoice: Boolean, duplicateReviewed: Boolean): List<String> {
        val missing = mutableListOf<String>()
        if (duplicateInvoice && !duplicateReviewed) missing.add("duplicate_review")
        if (pack == null) missing.add("item_id")
        val qty = receivedQty.trim().toIntOrNull()?.takeIf { it in 1..MAX_BILL_QTY }
        if (qty == null) missing.add("received_qty")
        val mrpPaise = parsePaise(mrp)
        if (mrpPaise == null || (pack != null && mrpPaise != pack.mrpPaise)) missing.add("mrp_paise")
        if (netCostPaise() == null) missing.add("purchase_cost_paise")
        if (batch.trim().isEmpty() || batch.trim().length > 40) missing.add("batch_code")
        if (runCatching { LocalDate.parse(expiry.trim()) }.isFailure) missing.add("expiry_on")
        return missing.distinct()
    }

    fun toRequest(duplicateInvoice: Boolean, duplicateReviewed: Boolean): StockIntakeIn? {
        if (duplicateInvoice && !duplicateReviewed) return null
        val product = pack ?: return null
        val qty = receivedQty.trim().toIntOrNull()?.takeIf { it in 1..MAX_BILL_QTY } ?: return null
        val mrpPaise = parsePaise(mrp)?.takeIf { it == product.mrpPaise } ?: return null
        val costPaise = netCostPaise() ?: return null
        val batchCode = batch.trim().takeIf { it.isNotEmpty() && it.length <= 40 } ?: return null
        val expiryDate = runCatching { LocalDate.parse(expiry.trim()) }.getOrNull()?.takeIf { it.year in 1..9999 } ?: return null
        return StockIntakeIn(product.id, batchCode, expiryDate.toString(), qty, mrpPaise, costPaise)
    }

    companion object {
        fun fromApi(row: BillPhotoRowOut, catalogue: List<CatalogueItemOut>): BillPhotoDraftRow {
            val byId = catalogue.associateBy { it.id }
            return BillPhotoDraftRow(
                candidates = row.candidates.orEmpty(),
                pack = row.itemId?.let(byId::get),
                orderedQty = row.orderedQty?.toString().orEmpty(),
                // Ordered quantity is never auto-treated as received until owner confirms what arrived.
                receivedQty = "",
                unitKind = if (row.unitKind == "cases") "cases" else "packs",
                mrp = row.mrpPaise?.let(::paiseText).orEmpty(),
                grossCost = row.purchaseCostPaise?.let(::paiseText).orEmpty(),
                discountPct = row.discountPct?.let {
                    BigDecimal.valueOf(it).stripTrailingZeros().toPlainString()
                }.orEmpty(),
                discountRs = row.discountPaise?.let(::paiseText).orEmpty(),
                batch = row.batchCode.orEmpty(),
                expiry = row.expiryOn.orEmpty(),
                expiryHint = row.expiryHint,
                uncertainFields = row.uncertainFields.orEmpty().toSet(),
                lineLabel = row.lineLabel
            )
        }

        private fun paiseText(paise: Int): String = BigDecimal.valueOf(paise.toLong(), 2).stripTrailingZeros().toPlainString()

        private fun parsePaise(text: String): Int? {
            val clean = text.trim().replace(',', '.')
            if (clean.length > 12 || !billDecimal.matches(clean)) return null
            return clean.toBigDecimal().movePointRight(2).toLong()
                .takeIf { it in 0..MAX_BILL_MONEY_PAISE }?.toInt()
        }
    }
}
