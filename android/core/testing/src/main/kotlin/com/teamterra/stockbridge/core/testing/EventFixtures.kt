package com.teamterra.stockbridge.core.testing

/** Server frames as JSON text, shaped like backend/app/realtime (ARCHITECTURE section 5). */
object EventFixtures {
    fun ready(headSeq: Int, routeId: String = ROUTE) = """{"type":"ready","head_seq":$headSeq,"route_id":"$routeId"}"""

    fun resync(headSeq: Int, routeId: String = ROUTE) = """{"type":"resync","head_seq":$headSeq,"route_id":"$routeId"}"""

    fun ping(headSeq: Int, routeId: String = ROUTE) = """{"type":"ping","head_seq":$headSeq,"route_id":"$routeId"}"""

    fun event(seq: Int, type: String = "sale.saved", entityId: String = "sale-$seq", version: Int = 1) =
        """{"seq":$seq,"type":"$type","channel":"shop:shop-1","occurred_at":"2026-12-12T10:41:07Z",""" +
            """"entity":"sale","entity_id":"$entityId","version":$version,"data":{}}"""

    const val ROUTE = "route-1"
}
