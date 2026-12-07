package com.teamterra.stockbridge.feature.requests.ui

import androidx.compose.runtime.Composable
import com.teamterra.stockbridge.core.designsystem.component.StockbridgePreviews
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.model.api.DeliveryDocument
import com.teamterra.stockbridge.core.model.api.DocumentOut
import com.teamterra.stockbridge.core.model.api.WaitingCount
import com.teamterra.stockbridge.core.model.api.WaitingLine
import com.teamterra.stockbridge.feature.requests.data.AnswerResult
import com.teamterra.stockbridge.feature.requests.data.DeclineReason
import com.teamterra.stockbridge.feature.requests.data.InboxLoad
import com.teamterra.stockbridge.feature.requests.data.InboxState
import com.teamterra.stockbridge.feature.requests.data.LocalAnswer
import com.teamterra.stockbridge.feature.requests.data.LocalAnswerState
import com.teamterra.stockbridge.feature.requests.data.Offer
import com.teamterra.stockbridge.feature.requests.data.OfferKind
import com.teamterra.stockbridge.feature.requests.data.OfferStatus
import com.teamterra.stockbridge.feature.requests.data.PlanNote
import java.time.Instant
import java.time.LocalDate

// Indicative prices for previews only.
private val today = LocalDate.now()

private val bournvita =
    Offer(
        id = "r1",
        shopId = "shop-1",
        kind = OfferKind.TakeClearance,
        qty = 6,
        item = "Bournvita 500 g",
        itemId = "bournvita_500g",
        batch = "BV2611K",
        expiryOn = today.plusDays(20),
        vanOn = today.plusDays(1),
        unitPricePaise = 19_900,
        distributorPricePaise = 23_200,
        weeklySales = 3,
        simulated = true,
        createdAt = Instant.now().minusSeconds(600)
    )

private val bread =
    Offer(
        id = "r2",
        shopId = "shop-1",
        kind = OfferKind.Return,
        qty = 48,
        item = "Britannia bread 400 g",
        itemId = "bread_400g",
        batch = "BR0612A",
        expiryOn = today.plusDays(2),
        vanOn = today.plusDays(1),
        unitPricePaise = 4_500,
        creditPaise = 216_000,
        createdAt = Instant.now().minusSeconds(3_600)
    )

private val breadVan =
    Offer(
        id = "r3",
        shopId = "shop-1",
        kind = OfferKind.Reschedule,
        qty = 24,
        item = "Britannia bread 400 g",
        itemId = "bread_400g",
        batch = null,
        expiryOn = null,
        vanOn = today.plusDays(2),
        fromOn = today,
        unitPricePaise = 0,
        createdAt = Instant.now().minusSeconds(300)
    )

private val inbox =
    InboxState(
        shopId = "shop-1",
        load = InboxLoad.Ready,
        offers = listOf(breadVan, bournvita, bread).associateBy { it.id },
        note = PlanNote("Good Day cashew", PlanNote.Kind.Withdrawn)
    )

@StockbridgePreviews
@Composable
private fun InboxPreview() = StockbridgeTheme {
    InboxScreen(InboxUi(inbox), openOffer = {}, openHistory = {}, onRetry = {}, onNoteSeen = {})
}

@StockbridgePreviews
@Composable
private fun InboxEmptyPreview() = StockbridgeTheme {
    InboxScreen(InboxUi(InboxState(shopId = "shop-1", load = InboxLoad.Ready), online = false), openOffer = {
    }, openHistory = {}, onRetry = {}, onNoteSeen = {})
}

private val noActions = OfferActions(onBack = {}, onAnswer = { _, _, _ -> }, onListen = {})

@StockbridgePreviews
@Composable
private fun OfferTakePreview() = StockbridgeTheme {
    OfferScreen(OfferUi.Ready(bournvita, local = null, canAnswer = true, online = true), result = null, actions = noActions)
}

@StockbridgePreviews
@Composable
private fun OfferReschedulePreview() = StockbridgeTheme {
    OfferScreen(OfferUi.Ready(breadVan, local = null, canAnswer = true, online = true), result = null, actions = noActions)
}

@StockbridgePreviews
@Composable
private fun OfferRescheduleAnsweredPreview() = StockbridgeTheme {
    OfferScreen(
        OfferUi.Ready(breadVan, LocalAnswer(24, null, LocalAnswerState.Sent), canAnswer = true, online = true),
        result = AnswerResult.Saved,
        actions = noActions
    )
}

@StockbridgePreviews
@Composable
private fun OfferReturnPreview() = StockbridgeTheme {
    OfferScreen(OfferUi.Ready(bread, local = null, canAnswer = true, online = true), result = null, actions = noActions)
}

@StockbridgePreviews
@Composable
private fun OfferAnsweredPreview() = StockbridgeTheme {
    OfferScreen(
        OfferUi.Ready(bournvita, LocalAnswer(4, null, LocalAnswerState.Sending), canAnswer = true, online = false),
        result = AnswerResult.Saved,
        actions = noActions
    )
}

@StockbridgePreviews
@Composable
private fun OfferWithdrawnPreview() = StockbridgeTheme {
    OfferScreen(
        OfferUi.Ready(bread.copy(status = OfferStatus.Withdrawn), null, canAnswer = true, online = true),
        result = null,
        actions = noActions
    )
}

@StockbridgePreviews
@Composable
private fun HistoryPreview() = StockbridgeTheme {
    val doc =
        DocumentOut(
            id = "d1",
            type = "credit_note",
            number = "CN-2612-014",
            shopId = "shop-1",
            lotId = "lot-1",
            lines = emptyList(),
            amountPaise = 216_000,
            status = "draft",
            label = "Draft",
            createdAt = "2026-12-06T09:00:00Z"
        )
    HistoryScreen(
        HistoryUi.Ready(
            listOf(
                bread.copy(status = OfferStatus.Accepted, acceptedQty = 48, documentIds = listOf("d1")),
                bournvita.copy(status = OfferStatus.Declined, acceptedQty = 0, declineReason = DeclineReason.NoSpace)
            ),
            mapOf("d1" to doc)
        ),
        onBack = {},
        openDocument = {},
        onRetry = {}
    )
}

// Synthetic: Sri Sai Super Mart's drop on Route 4 (task 26).
private val waitingCount =
    WaitingCount(
        stopId = "stop-3",
        submissionId = "count-3",
        action = "drop",
        lines = listOf(WaitingLine("m3", "horlicks_500", "Horlicks 500 g", "B2307", expectedQty = 9, countedQty = 7)),
        documents = listOf(DeliveryDocument("d2", "invoice", "INV-212", handedOver = true)),
        code = "4821",
        codeExpiresAt = "2026-12-11T10:45:00Z",
        submittedAt = "2026-12-11T10:15:00Z"
    )

@StockbridgePreviews
@Composable
private fun CountPreview() = StockbridgeTheme {
    CountScreen(CountsUi(loading = false, counts = listOf(waitingCount), canAnswer = true), {}, {}, {}, { _, _ -> })
}

@StockbridgePreviews
@Composable
private fun CountConfirmedPreview() = StockbridgeTheme {
    CountScreen(CountsUi(loading = false, answered = CountAnswer.Confirmed), {}, {}, {}, { _, _ -> })
}
