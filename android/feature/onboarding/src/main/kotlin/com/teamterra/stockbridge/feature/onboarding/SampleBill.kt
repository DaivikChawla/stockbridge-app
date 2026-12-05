package com.teamterra.stockbridge.feature.onboarding

/**
 * **Simulated** bill-photo reading: the lines a distributor bill would give, with real catalogue items and MRPs
 * from the server. Batch codes start with JC so they never clash with a seeded batch's dates. The screen shows the
 * Simulated tag wherever this appears (AGENTS.md section 5).
 */
internal object SampleBill {
    data class Line(val itemId: String, val batchCode: String, val expiryOn: String, val qty: Int)

    val lines: List<Line> =
        listOf(
            Line("parle_g_10", "JC2611PG", "2027-05-20", 48),
            Line("maggi_14", "JC2611MG", "2027-08-15", 24),
            Line("tata_salt_1kg", "JC2611TS", "2028-10-01", 10),
            Line("surf_10", "JC2611SE", "2028-04-01", 36),
            Line("dairymilk_10", "JC2611DM", "2027-08-30", 20),
            Line("colgate_100", "JC2611CG", "2028-09-01", 6),
            Line("lays_10", "JC2611LY", "2027-03-25", 24),
            Line("bournvita_500", "JC2611BV", "2027-11-30", 4)
        )

    /** The Tally/Busy CSV the import endpoint takes. */
    fun csv(lines: List<BillLine>): ByteArray = buildString {
        append("item_id,batch_code,expiry_on,mfg_on,qty\n")
        lines.forEach { append("${it.itemId},${it.batchCode},${it.expiryOn},,${it.qty}\n") }
    }.toByteArray(Charsets.UTF_8)
}
