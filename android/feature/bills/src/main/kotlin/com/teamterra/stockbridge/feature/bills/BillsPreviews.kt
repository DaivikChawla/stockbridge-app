package com.teamterra.stockbridge.feature.bills

import androidx.compose.runtime.Composable
import com.teamterra.stockbridge.core.designsystem.component.StockbridgePreviews
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.model.api.CatalogueItemOut
import com.teamterra.stockbridge.core.model.api.SaleEditOut
import com.teamterra.stockbridge.core.model.api.SaleLineOut
import com.teamterra.stockbridge.core.model.api.SaleOut
import com.teamterra.stockbridge.feature.counter.data.ManualDraft
import java.time.LocalDate

private val billsCatalogue =
    listOf(
        CatalogueItemOut("parle_g_10", "Parle-G", "₹10", "biscuits", 1000, 180, emptyList(), emptyMap(), true),
        CatalogueItemOut("surf_20", "Surf Excel", "₹20", "home care", 2000, 720, emptyList(), emptyMap(), true),
        CatalogueItemOut("maggi_14", "Maggi", "70 g", "noodles", 1400, 270, emptyList(), emptyMap(), true),
        CatalogueItemOut("lays_10", "Lay's", "₹10", "chips", 1000, 120, emptyList(), emptyMap(), true),
        CatalogueItemOut("tata_salt_1kg", "Tata Salt", "1 kg", "staples", 2800, 720, emptyList(), emptyMap(), true),
        CatalogueItemOut("goodday_10", "Good Day", "₹10", "biscuits", 1000, 180, emptyList(), emptyMap(), true)
    ).associateBy { it.id }

private fun sale(
    id: String,
    at: String,
    lines: List<SaleLineOut>,
    status: String = "saved",
    paid: Int? = lines.sumOf {
        it.qty *
            it.unitPricePaise
    },
    source: String = "upi"
) = SaleOut(
    id = id,
    shopId = "shop-1",
    mode = "auto",
    status = status,
    paidPaise = paid,
    totalPaise = lines.sumOf { it.qty * it.unitPricePaise },
    paymentSource = source,
    parser = "llm",
    checksumResult = if (status == "saved") "match" else "mismatch",
    clientCreatedAt = at,
    lines = lines,
    upiApp = if (source == "upi") "phonepe" else null,
    editable = true,
    editableUntil = "2026-12-06T05:22:00Z"
)

private val today = LocalDate.of(2026, 12, 6)

private val previewSales =
    listOf(
        sale(
            "a",
            "2026-12-06T05:12:00Z",
            listOf(SaleLineOut("parle_g_10", 3, 1000, "teen Parle-G"), SaleLineOut("surf_20", 1, 2000, "ek Surf"))
        ),
        sale(
            "b",
            "2026-12-06T05:08:00Z",
            listOf(SaleLineOut("surf_20", 1, 2000), SaleLineOut("goodday_10", 1, 1000)),
            status = "flagged",
            paid = 4000
        ),
        sale("c", "2026-12-06T05:01:00Z", listOf(SaleLineOut("maggi_14", 2, 1400), SaleLineOut("lays_10", 1, 1000))),
        sale(
            "d",
            "2026-12-06T04:50:00Z",
            listOf(SaleLineOut("tata_salt_1kg", 1, 2800)),
            status = "cash_confirmed",
            paid = null,
            source = "cash"
        )
    )

@StockbridgePreviews
@Composable
private fun BillsTodayPreview() {
    StockbridgeTheme {
        BillsContent(
            BillsUi(
                BillRange.Today,
                Load.Ready,
                summarize(previewSales.mapNotNull(::rowOf), BillRange.Today, today),
                billsCatalogue,
                today
            ),
            {},
            {},
            {}
        )
    }
}

@StockbridgePreviews
@Composable
private fun BillsEmptyPreview() {
    StockbridgeTheme {
        BillsContent(BillsUi(BillRange.Today, Load.Ready, summarize(emptyList(), BillRange.Today, today), today = today), {}, {}, {})
    }
}

@StockbridgePreviews
@Composable
private fun BillDetailPreview() {
    val edited =
        previewSales[0].copy(
            edits = listOf(
                SaleEditOut("2026-12-06T05:14:00Z", "owner", listOf(SaleLineOut("parle_g_10", 5, 1000)), 5000, "saved", 5000, "saved")
            )
        )
    StockbridgeTheme { BillDetailContent(BillDetailUi(sale = edited, load = Load.Ready, catalogue = billsCatalogue), null) {} }
}

@StockbridgePreviews
@Composable
private fun BillEditorPreview() {
    var d = ManualDraft("e")
    previewSales[1].lines.forEach { d = d.add(it.itemId, it.qty) }
    d = d.setQty("goodday_10", 2)
    StockbridgeTheme {
        BillDetailContent(BillDetailUi(sale = previewSales[1], load = Load.Ready, catalogue = billsCatalogue, editing = d), null) {}
    }
}
