package com.teamterra.stockbridge.feature.stock.ui

import com.teamterra.stockbridge.core.model.api.CatalogueItemOut
import com.teamterra.stockbridge.core.model.api.StockIntakeIn
import com.teamterra.stockbridge.core.model.api.VoiceStockRowOut
import java.math.BigDecimal
import java.util.UUID

private const val MAX_DRAFT_QTY = 100_000

/**
 * Editable stock-intake draft row produced from an in-app voice note (p78).
 * Never infers an expiry date or units per case; stays blocked until every field is valid and confirmed.
 */
internal data class VoiceDraftRow(
    val rowId: String = UUID.randomUUID().toString(),
    val candidates: List<String> = emptyList(),
    val draft: IntakeDraft = IntakeDraft(),
    val unitKind: String = "packs",
    val cases: String = "",
    val unitsPerCase: String = "",
    val expiryHint: String? = null,
    val uncertainFields: Set<String> = emptySet(),
    val spokenLabel: String = "",
    val idempotencyKey: String = UUID.randomUUID().toString(),
    val sending: Boolean = false,
    val confirmedQty: Int? = null,
    val error: IntakeError? = null
) {
    /** Computed total pack count when the owner entered both cases and units per case. */
    fun effectiveQtyText(): String {
        if (unitKind != "cases") return draft.qty
        val c = cases.trim().toIntOrNull()?.takeIf { it in 1..MAX_DRAFT_QTY } ?: return ""
        val upc = unitsPerCase.trim().toIntOrNull()?.takeIf { it in 1..MAX_DRAFT_QTY } ?: return ""
        val total = c.toLong() * upc.toLong()
        return if (total in 1..MAX_DRAFT_QTY.toLong()) total.toString() else ""
    }

    /** Normalized [IntakeDraft] passed to the shared #137 validator. */
    fun effectiveDraft(): IntakeDraft = draft.copy(qty = effectiveQtyText())

    /** Non-null only when pack, quantity (or cases × units/case), matching MRP, cost, batch, and ISO expiry are valid. */
    fun toRequest(): StockIntakeIn? = effectiveDraft().request()

    /** Human-readable field keys keeping this row blocked from confirmation. */
    fun blockedFields(): List<String> {
        val missing = mutableListOf<String>()
        if (draft.pack == null) missing.add("item_id")
        if (unitKind == "cases" && unitsPerCase.trim().toIntOrNull()?.takeIf { it > 0 } == null) {
            missing.add("units_per_case")
        }
        val eff = effectiveDraft()
        if (eff.qty.trim().toIntOrNull()?.takeIf { it in 1..MAX_DRAFT_QTY } == null) missing.add("qty")
        if (eff.request() == null) {
            val pack = draft.pack
            val mrp = asPaiseOrNull(draft.mrp)
            if (mrp == null || (pack != null && mrp != pack.mrpPaise)) missing.add("mrp_paise")
            if (asPaiseOrNull(draft.cost) == null) missing.add("purchase_cost_paise")
            if (draft.batch.trim().isEmpty() || draft.batch.trim().length > 40) missing.add("batch_code")
            if (runCatching { java.time.LocalDate.parse(draft.expiry.trim()) }.isFailure) missing.add("expiry_on")
        }
        return missing.distinct()
    }

    companion object {
        fun fromApi(row: VoiceStockRowOut, catalogue: List<CatalogueItemOut>): VoiceDraftRow {
            val byId = catalogue.associateBy { it.id }
            val pack = row.itemId?.let(byId::get)
            val mrpText = row.mrpPaise?.let(::paiseToRupeeText).orEmpty()
            val costText = row.purchaseCostPaise?.let(::paiseToRupeeText).orEmpty()
            return VoiceDraftRow(
                candidates = row.candidates.orEmpty(),
                draft = IntakeDraft(
                    pack = pack,
                    qty = row.qty?.toString().orEmpty(),
                    mrp = mrpText,
                    cost = costText,
                    batch = row.batchCode.orEmpty(),
                    // Never infer an expiry date from shelf life or partial month-only hint.
                    expiry = row.expiryOn.orEmpty()
                ),
                unitKind = if (row.unitKind == "cases") "cases" else "packs",
                cases = row.cases?.toString().orEmpty(),
                unitsPerCase = row.unitsPerCase?.toString().orEmpty(),
                expiryHint = row.expiryHint,
                uncertainFields = row.uncertainFields.orEmpty().toSet(),
                spokenLabel = row.spokenLabel
            )
        }

        private fun paiseToRupeeText(paise: Int): String = BigDecimal.valueOf(paise.toLong(), 2).stripTrailingZeros().toPlainString()

        private fun asPaiseOrNull(text: String): Int? {
            val amount = text.trim().replace(',', '.')
            if (amount.length > 12 || !Regex("[0-9]+(?:\\.[0-9]{1,2})?").matches(amount)) return null
            return amount.toBigDecimal().movePointRight(2).toLong()
                .takeIf { it in 0..2_000_000_000L }?.toInt()
        }
    }
}
