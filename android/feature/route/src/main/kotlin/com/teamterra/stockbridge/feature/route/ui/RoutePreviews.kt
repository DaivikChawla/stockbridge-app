package com.teamterra.stockbridge.feature.route.ui

import androidx.compose.runtime.Composable
import com.teamterra.stockbridge.core.designsystem.component.StockbridgePreviews
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.model.api.DeliveryDocument
import com.teamterra.stockbridge.core.model.api.DeliveryItem
import com.teamterra.stockbridge.core.model.api.DeliveryPlanOut
import com.teamterra.stockbridge.core.model.api.DeliveryStop
import com.teamterra.stockbridge.core.network.realtime.StreamState
import com.teamterra.stockbridge.feature.route.data.HandOver
import com.teamterra.stockbridge.feature.route.data.RouteAccess
import com.teamterra.stockbridge.feature.route.data.RouteFreshness
import com.teamterra.stockbridge.feature.route.data.RouteLoad
import com.teamterra.stockbridge.feature.route.data.RouteState
import com.teamterra.stockbridge.feature.route.data.StopChange

// Synthetic Route 4 from the seed (Jayanagar to JP Nagar): previews only.
private fun stop(
    seq: Int,
    shop: String,
    name: String,
    action: String,
    item: String,
    qty: Int,
    status: String = "pending",
    papers: List<DeliveryDocument> = emptyList()
) = DeliveryStop(
    id = "stop-$seq",
    seq = seq,
    shopId = shop,
    shopName = name,
    address = "Jayanagar 4th Block, Bengaluru",
    lat = 12.92 + seq * 0.004,
    lng = 77.58 + seq * 0.003,
    action = action,
    status = status,
    items = listOf(DeliveryItem("m$seq", "i$seq", item, qty, action, "lot-$seq", "B2307", "2027-01-15")),
    documents = papers
)

private val plan =
    DeliveryPlanOut(
        planId = "plan-1",
        routeId = "route-1",
        routeName = "Route 4, Jayanagar to JP Nagar",
        runOn = "2026-12-11",
        version = 3,
        depotLat = 12.8985,
        depotLng = 77.57,
        synthetic = true,
        stops =
            listOf(
                stop(
                    1,
                    "arora",
                    "Mahaveer Kirana",
                    "pick_up",
                    "Good Day",
                    20,
                    status = "done",
                    papers = listOf(DeliveryDocument("d1", "credit_note", "CN-104"))
                ),
                stop(2, "bansal", "Manjunatha Provisions", "drop", "Horlicks 500 g", 8, status = "done"),
                stop(
                    3,
                    "sethi",
                    "Sri Sai Super Mart",
                    "drop",
                    "Dettol soap 75 g",
                    9,
                    papers = listOf(DeliveryDocument("d2", "invoice", "INV-212"))
                ),
                stop(4, "kaur", "New Hira Provisions", "drop", "Horlicks 500 g", 3),
                stop(5, "verma", "Basava General Stores", "pick_up", "Britannia bread 400 g", 3),
                stop(6, "goyal", "Brindavan Super Mart", "drop", "Britannia bread 400 g", 3)
            )
    )

private val ready =
    RouteUi(
        route =
            RouteState(
                access = RouteAccess.Ok,
                routeId = "route-1",
                load = RouteLoad.Ready,
                plan = plan,
                changes = mapOf("sethi:drop" to StopChange.Count(12), "kaur:drop" to StopChange.New),
                newVersion = 3
            ),
        stream = StreamState.Live(42)
    )

@StockbridgePreviews
@Composable
private fun TodayPreview() = StockbridgeTheme { TodayContent(ready, {}, {}, {}, {}, {}) }

@StockbridgePreviews
@Composable
private fun TodayEmptyPreview() = StockbridgeTheme {
    TodayContent(RouteUi(RouteState(access = RouteAccess.Ok, load = RouteLoad.Ready), stream = StreamState.Live(1)), {}, {}, {}, {}, {})
}

@StockbridgePreviews
@Composable
private fun TodayFailedPreview() = StockbridgeTheme {
    TodayContent(RouteUi(RouteState(access = RouteAccess.Ok, load = RouteLoad.Failed), online = false), {}, {}, {}, {}, {})
}

@StockbridgePreviews
@Composable
private fun RoutePreview() = StockbridgeTheme {
    RouteContent(ready, LocationAsk(granted = false, asked = false, dismissed = false), {}, {}, {}, {}, {}, {}, {}, {}, {})
}

private object NoActions : HandOverActions {
    override fun setCount(moveId: String, n: Int, planned: Int) = Unit

    override fun checkBatch(checked: Boolean) = Unit

    override fun tickPaper(id: String, on: Boolean) = Unit

    override fun typeCode(raw: String) = Unit
}

@Composable
private fun StopAt(ui: RouteUi, key: String, hand: HandOverUi = HandOverUi()) =
    StopContent(ui, ui.route.day?.visit(key), hand, NoActions, {}, {}, {})

private fun withStop(status: String, counted: Map<String, Int>? = null, reason: String? = null) = ready.copy(
    route =
        ready.route.copy(
            plan = plan.copy(
                stops = plan.stops.map {
                    if (it.shopId ==
                        "sethi"
                    ) {
                        it.copy(status = status, counted = counted, failReason = reason)
                    } else {
                        it
                    }
                }
            ),
            changes = emptyMap()
        )
)

@StockbridgePreviews
@Composable
private fun StopPreview() = StockbridgeTheme { StopAt(ready, "sethi:drop", HandOverUi(counts = mapOf("m3" to 7), batchChecked = true)) }

@StockbridgePreviews
@Composable
private fun StopWaitingPreview() = StockbridgeTheme {
    StopAt(withStop("awaiting_owner", mapOf("m3" to 9)), "sethi:drop", HandOverUi(code = "48"))
}

@StockbridgePreviews
@Composable
private fun StopDonePreview() = StockbridgeTheme { StopAt(withStop("done", mapOf("m3" to 9)), "sethi:drop") }

@StockbridgePreviews
@Composable
private fun StopRefusedPreview() = StockbridgeTheme { StopAt(withStop("retry", reason = "owner_refused"), "sethi:drop") }

@StockbridgePreviews
@Composable
private fun StopWrongCodePreview() = StockbridgeTheme {
    StopAt(withStop("awaiting_owner", mapOf("m3" to 9)), "sethi:drop", HandOverUi(result = HandOver.Refused("wrong_code")))
}

@StockbridgePreviews
@Composable
private fun TodayOutOfDatePreview() = StockbridgeTheme {
    TodayContent(ready.copy(route = ready.route.copy(freshness = RouteFreshness.OutOfDate)), {}, {}, {}, {}, {})
}

@StockbridgePreviews
@Composable
private fun StopUpdatingPreview() = StockbridgeTheme {
    StopAt(ready.copy(route = ready.route.copy(freshness = RouteFreshness.Updating)), "sethi:drop")
}

@StockbridgePreviews
@Composable
private fun StopGonePreview() = StockbridgeTheme { StopAt(ready, "gone:drop") }

@StockbridgePreviews
@Composable
private fun WrongRolePreview() = StockbridgeTheme { AccessProblem(RouteAccess.WrongRole) {} }
