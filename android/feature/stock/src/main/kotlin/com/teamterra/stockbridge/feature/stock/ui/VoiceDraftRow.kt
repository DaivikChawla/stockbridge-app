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

    /** What keeps this row from confirmation, one plain problem per field (empty when [toRequest] is non-null). */
    fun issues(): List<IntakeIssue> {
        val cases = IntakeIssue.UnitsPerCase.takeIf { unitKind == "cases" && unitsPerCase.trim().toIntOrNull()?.takeIf { it > 0 } == null }
        return listOfNotNull<IntakeIssue>(cases) + effectiveDraft().issues().filterNot { cases != null && it == IntakeIssue.Qty }
    }

    companion object {
        fun fromApi(row: VoiceStockRowOut, catalogue: List<CatalogueItemOut>): VoiceDraftRow {
            val byId = catalogue.associateBy { it.id }
            val pack = row.itemId?.let(byId::get)
            // An MRP the note didn't say is filled from the pack's own MRP, so the owner only checks it.
            val mrpText = (row.mrpPaise ?: pack?.mrpPaise)?.let(::paiseToRupeeText).orEmpty()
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
    }
}
