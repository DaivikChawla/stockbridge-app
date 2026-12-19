package com.teamterra.stockbridge.feature.stock.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.teamterra.stockbridge.core.designsystem.component.ButtonKind
import com.teamterra.stockbridge.core.designsystem.component.EmptyState
import com.teamterra.stockbridge.core.designsystem.component.ErrorState
import com.teamterra.stockbridge.core.designsystem.component.FateTag
import com.teamterra.stockbridge.core.designsystem.component.LoadingState
import com.teamterra.stockbridge.core.designsystem.component.LotCode
import com.teamterra.stockbridge.core.designsystem.component.PaperChit
import com.teamterra.stockbridge.core.designsystem.component.RedHand
import com.teamterra.stockbridge.core.designsystem.component.StockbridgeButton
import com.teamterra.stockbridge.core.designsystem.component.formatRupees
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.designsystem.theme.tabularFigures
import com.teamterra.stockbridge.core.model.api.ShopStockOut
import com.teamterra.stockbridge.core.model.api.StockItemOut
import com.teamterra.stockbridge.core.model.api.StockLotOut
import com.teamterra.stockbridge.core.network.http.ApiError
import com.teamterra.stockbridge.core.ui.SbTopBar
import com.teamterra.stockbridge.feature.counter.ui.packPhoto
import com.teamterra.stockbridge.feature.stock.R
import com.teamterra.stockbridge.feature.stock.data.Doing
import com.teamterra.stockbridge.feature.stock.data.StockLoad
import com.teamterra.stockbridge.feature.stock.data.StockRules

/** One item (DESIGN.md 07 detail): on shelf, pace, MRP, its batches with their fates, and what Stockbridge is doing. */
@Composable
fun StockItemRoute(
    onBack: () -> Unit,
    openOffer: (String) -> Unit,
    openDocument: (String) -> Unit,
    vm: StockItemViewModel = hiltViewModel()
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    StockItemContent(ui, onBack, openOffer, openDocument, onRetry = vm::retry, onOfferLot = vm::offer)
}

@Composable
fun StockItemContent(
    ui: ItemUi,
    onBack: () -> Unit,
    openOffer: (String) -> Unit,
    openDocument: (String) -> Unit,
    onRetry: () -> Unit = {},
    onOfferLot: (String, Int) -> Unit = { _, _ -> }
) {
    val item = ui.item
    Scaffold(topBar = { SbTopBar(item?.let { "${it.name} ${it.pack}" } ?: stringResource(R.string.stock_title), onBack) }) { padding ->
        when {
            item != null ->
                ItemBody(
                    item,
                    Modifier.padding(padding),
                    openOffer,
                    openDocument,
                    offers = ui.state.stock?.takeIf { ui.state.isOwner }?.let {
                        OfferControls(it, ui.offering, ui.offerFailed, onOfferLot)
                    }
                )

            // Opened from a link with no shelf read yet, and the read failed: say so and offer Retry (task 24c).
            ui.state.stock == null && ui.state.load == StockLoad.Failed ->
                ErrorState(
                    stringResource(R.string.stock_failed_title),
                    stringResource(R.string.stock_failed_body),
                    Modifier.padding(padding).padding(StockbridgeTheme.spacing.gutter),
                    onRetry
                )

            ui.state.stock == null -> LoadingState(Modifier.padding(padding))

            else -> EmptyState(stringResource(R.string.stock_title), stringResource(R.string.stock_item_missing), Modifier.padding(padding))
        }
    }
}

/** p68: the owner's "offer to other shops" controls; null for a helper, who doesn't decide where stock goes. */
private data class OfferControls(
    val stock: ShopStockOut,
    val sending: String?,
    val failed: FailedOffer?,
    val onOffer: (String, Int) -> Unit
)

@Composable
private fun ItemBody(
    item: StockItemOut,
    modifier: Modifier,
    openOffer: (String) -> Unit,
    openDocument: (String) -> Unit,
    offers: OfferControls? = null
) {
    val spacing = StockbridgeTheme.spacing
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(spacing.gutter),
        verticalArrangement = Arrangement.spacedBy(spacing.l)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            packPhoto(item.itemId)?.let {
                Image(
                    painterResource(it),
                    contentDescription = null,
                    modifier = Modifier.size(spacing.xxxl * 2)
                )
                Spacer(Modifier.width(spacing.l))
            }
            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                Fact(stringResource(R.string.stock_on_shelf_l), item.onShelf.toString())
                item.sold30d?.let { Fact(stringResource(R.string.stock_sold30), it.toString()) }
                Fact(stringResource(R.string.stock_mrp), formatRupees(item.mrpPaise.toLong()))
            }
        }
        item.perDay?.takeIf { it > 0 }?.let {
            Text(
                stringResource(R.string.stock_per_week, Math.round(it * WEEK).toInt()),
                style = MaterialTheme.typography.bodyLarge
            )
        }
        Doing(item, openOffer, openDocument)
        if (item.lots.isNotEmpty()) {
            Text(
                stringResource(R.string.stock_batches),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics {
                    heading()
                }
            )
            item.lots.forEach { lot ->
                Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LotCode(lot.batchCode, Modifier.weight(1f))
                        StockRules.fateOf(lot.fate)?.let { FateTag(it) }
                    }
                    Text(
                        stringResource(R.string.stock_batch_line, lot.qty, shortDate(lot.expiryOn)),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    lot.unsoldAtExpiry?.takeIf {
                        it > 0
                    }?.let { Text(stringResource(R.string.stock_batch_unsold, it), style = MaterialTheme.typography.bodyMedium) }
                    lot.reservedQty.takeIf {
                        it > 0
                    }?.let { Text(stringResource(R.string.stock_batch_reserved, it), style = MaterialTheme.typography.bodyMedium) }
                    offers?.let { OfferLot(lot, it) }
                    HorizontalDivider(color = StockbridgeTheme.colors.rule)
                }
            }
        }
    }
}

@Composable
private fun Fact(label: String, value: String) {
    val spacing = StockbridgeTheme.spacing
    Row(verticalAlignment = Alignment.Bottom) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(spacing.xxxl * 3))
        Text(value, style = MaterialTheme.typography.titleLarge.tabularFigures(), fontWeight = FontWeight.Bold)
    }
}

/** "What Stockbridge is doing about it": the agent's answer in its red hand, with the way to act on it. */
@Composable
private fun Doing(item: StockItemOut, openOffer: (String) -> Unit, openDocument: (String) -> Unit) {
    val spacing = StockbridgeTheme.spacing
    val doing = StockRules.doing(item)
    PaperChit(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.s)) {
            Text(stringResource(R.string.stock_doing_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            when (doing) {
                is Doing.Offer -> {
                    RedHand(stringResource(if (doing.take) R.string.stock_doing_offer_take else R.string.stock_doing_offer_give))
                    StockbridgeButton(stringResource(R.string.stock_see_offer), { openOffer(doing.requestId) })
                }

                is Doing.Claim -> {
                    RedHand(stringResource(R.string.stock_doing_claim))
                    StockbridgeButton(stringResource(R.string.stock_see_draft), {
                        openDocument(doing.documentId)
                    }, kind = ButtonKind.Outlined)
                }

                Doing.Watching -> RedHand(stringResource(R.string.stock_doing_watching))

                Doing.Nothing -> Text(stringResource(R.string.stock_doing_nothing), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

private const val WEEK = 7

/**
 * p68: the owner asks Stockbridge to move this batch to a shop that will sell it. Nothing leaves now: the agent plans
 * it on its next run, the other owner says yes or no, and this owner confirms the give as usual.
 */
@Composable
private fun OfferLot(lot: StockLotOut, c: OfferControls) {
    val free = lot.qty - lot.reservedQty
    val offered = lot.offeredQty ?: 0
    val busy = c.sending == lot.lotId
    if (offered > 0) {
        Text(stringResource(R.string.stock_offer_done, offered), style = MaterialTheme.typography.bodyMedium)
        StockbridgeButton(
            stringResource(R.string.stock_offer_withdraw),
            { c.onOffer(lot.lotId, 0) },
            kind = ButtonKind.Text,
            enabled = !busy
        )
    } else if (StockRules.canOffer(lot, c.stock)) {
        StockbridgeButton(
            stringResource(R.string.stock_offer_button, free),
            { c.onOffer(lot.lotId, free) },
            kind = ButtonKind.Outlined,
            enabled = !busy
        )
    }
    val failure = c.failed?.takeIf { it.lotId == lot.lotId }
    if (failure != null && !busy) {
        Text(stringResource(offerErrorText(failure.error)), style = MaterialTheme.typography.bodyMedium)
    }
}

internal fun offerErrorText(error: ApiError): Int = when (error) {
    ApiError.Offline, ApiError.Timeout -> R.string.stock_offer_failed

    is ApiError.Http -> when (error.code) {
        "too_close_to_expiry" -> R.string.stock_offer_too_close
        "not_sharing" -> R.string.stock_offer_not_sharing
        else -> R.string.stock_offer_refused
    }

    else -> R.string.stock_offer_refused
}
