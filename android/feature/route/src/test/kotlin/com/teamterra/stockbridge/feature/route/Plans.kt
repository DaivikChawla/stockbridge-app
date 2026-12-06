package com.teamterra.stockbridge.feature.route

import com.teamterra.stockbridge.core.model.api.DeliveryDocument
import com.teamterra.stockbridge.core.model.api.DeliveryItem
import com.teamterra.stockbridge.core.model.api.DeliveryPlanOut
import com.teamterra.stockbridge.core.model.api.DeliveryStop

/** Route 4 as the seed plans it: two pick-ups, then drops (synthetic). */
object Plans {
    fun stop(
        seq: Int,
        shop: String,
        action: String,
        qty: Int,
        status: String = "pending",
        id: String = "stop-$shop-$seq",
        papers: List<DeliveryDocument> = emptyList(),
        item: String = "Horlicks 500 g"
    ) = DeliveryStop(
        id = id,
        seq = seq,
        shopId = shop,
        shopName = "Shop $shop",
        address = "Jayanagar 4th Block, Bengaluru",
        lat = 12.92 + seq / 1000.0,
        lng = 77.58 + seq / 1000.0,
        action = action,
        status = status,
        items = listOf(DeliveryItem("move-$shop", "horlicks_500", item, qty, action, "lot-1", "B2307", "2027-01-15")),
        documents = papers
    )

    fun plan(version: Int = 1, runOn: String = "2026-12-11", stops: List<DeliveryStop> = default(), id: String = "plan-$runOn-$version") =
        DeliveryPlanOut(
            planId = id,
            routeId = "route-1",
            routeName = "Route 4, Jayanagar to JP Nagar",
            runOn = runOn,
            version = version,
            depotLat = 12.8985,
            depotLng = 77.57,
            synthetic = true,
            stops = stops
        )

    fun default() = listOf(
        stop(1, "sharma", "pick_up", 9, papers = listOf(DeliveryDocument("d1", "credit_note", "CN-101"))),
        stop(2, "verma", "pick_up", 19),
        stop(3, "sethi", "drop", 19, papers = listOf(DeliveryDocument("d2", "invoice", "INV-101"))),
        stop(4, "bansal", "drop", 9, papers = listOf(DeliveryDocument("d3", "clearance_bill", "CB-101")))
    )
}
