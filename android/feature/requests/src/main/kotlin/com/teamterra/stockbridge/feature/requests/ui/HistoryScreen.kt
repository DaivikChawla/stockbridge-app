package com.teamterra.stockbridge.feature.requests.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.teamterra.stockbridge.core.designsystem.R as DsR
import com.teamterra.stockbridge.core.designsystem.component.ButtonKind
import com.teamterra.stockbridge.core.designsystem.component.EmptyState
import com.teamterra.stockbridge.core.designsystem.component.ErrorState
import com.teamterra.stockbridge.core.designsystem.component.LedgerMargin
import com.teamterra.stockbridge.core.designsystem.component.LoadingState
import com.teamterra.stockbridge.core.designsystem.component.PaperChit
import com.teamterra.stockbridge.core.designsystem.component.SimulatedTag
import com.teamterra.stockbridge.core.designsystem.component.StatusTag
import com.teamterra.stockbridge.core.designsystem.component.StockbridgeButton
import com.teamterra.stockbridge.core.designsystem.component.TagTone
import com.teamterra.stockbridge.core.designsystem.component.formatRupees
import com.teamterra.stockbridge.core.designsystem.component.ledgerPaper
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.model.api.DocumentOut
import com.teamterra.stockbridge.core.ui.SbTopBar
import com.teamterra.stockbridge.feature.requests.R
import com.teamterra.stockbridge.feature.requests.data.Offer
import com.teamterra.stockbridge.feature.requests.data.OfferStatus
import java.time.ZoneId

/** Recent offers: what was asked, the answer, and the drafts it made. One job: look back. */
@Composable
fun HistoryRoute(onBack: () -> Unit, openDocument: (String) -> Unit, vm: HistoryViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    HistoryScreen(ui, onBack, openDocument, vm::load)
}

@Composable
fun HistoryScreen(ui: HistoryUi, onBack: () -> Unit, openDocument: (String) -> Unit, onRetry: () -> Unit) {
    val spacing = StockbridgeTheme.spacing
    Scaffold(topBar = { SbTopBar(stringResource(R.string.requests_recent), onBack = onBack) }) { padding ->
        val list = rememberLazyListState()
        LazyColumn(
            Modifier.padding(padding).fillMaxSize().ledgerPaper(list),
            state = list,
            contentPadding = PaddingValues(start = LedgerMargin.contentStart, end = spacing.gutter, top = spacing.m, bottom = spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(spacing.m)
        ) {
            when (ui) {
                HistoryUi.Loading -> item { LoadingState() }

                HistoryUi.Failed ->
                    item {
                        ErrorState(
                            stringResource(R.string.history_error_title),
                            stringResource(R.string.requests_error_body),
                            onRetry = onRetry
                        )
                    }

                is HistoryUi.Ready -> {
                    if (ui.offers.isEmpty()) {
                        item { EmptyState(stringResource(R.string.history_empty_title), stringResource(R.string.history_empty_body)) }
                    }
                    items(ui.offers, key = { it.id }) { o ->
                        HistoryRow(o, o.documentIds.mapNotNull { ui.documents[it] }, openDocument, Modifier.animateItem())
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryRow(o: Offer, docs: List<DocumentOut>, openDocument: (String) -> Unit, modifier: Modifier = Modifier) {
    val spacing = StockbridgeTheme.spacing
    PaperChit(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            Text(o.item, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(verbLine(o), style = MaterialTheme.typography.bodyLarge)
            AnswerTag(o)
            o.createdAt?.let {
                Text(
                    dayLabel(it.atZone(ZoneId.systemDefault()).toLocalDate()),
                    style = MaterialTheme.typography.bodyMedium,
                    color = StockbridgeTheme.colors.inkSoft
                )
            }
            // An answer or a draft that came from the dashboard's demo panel, not from an owner.
            if (o.simulated || docs.any { it.simulated }) SimulatedTag()
            if (o.kind.isOffer && (o.status == OfferStatus.Accepted || o.status == OfferStatus.Partial)) {
                if (docs.isEmpty()) {
                    Text(
                        stringResource(R.string.history_no_docs),
                        style = MaterialTheme.typography.bodyMedium,
                        color = StockbridgeTheme.colors.inkSoft
                    )
                }
                docs.forEach { d ->
                    StockbridgeButton(
                        "${docTitle(d)} · ${formatRupees(d.amountPaise.toLong())}",
                        onClick = { openDocument(d.id) },
                        modifier = Modifier.fillMaxWidth(),
                        kind = ButtonKind.Outlined
                    )
                }
            }
        }
    }
}

@Composable
private fun AnswerTag(o: Offer) {
    val accepted = o.acceptedQty ?: 0
    when (o.status) {
        OfferStatus.Waiting -> StatusTag(stringResource(R.string.history_waiting), TagTone.Warning, DsR.drawable.sb_ic_schedule)

        OfferStatus.Accepted -> StatusTag(stringResource(R.string.history_yes, accepted), TagTone.Success, DsR.drawable.sb_ic_check_circle)

        OfferStatus.Partial -> StatusTag(
            stringResource(R.string.history_only, accepted, o.qty),
            TagTone.Success,
            DsR.drawable.sb_ic_check_circle
        )

        OfferStatus.Declined ->
            StatusTag(
                o.declineReason?.let { stringResource(R.string.history_no_reason, reasonWords(it)) } ?: stringResource(R.string.history_no),
                TagTone.Neutral,
                DsR.drawable.sb_ic_remove
            )

        OfferStatus.Expired -> StatusTag(stringResource(R.string.history_expired), TagTone.Neutral, DsR.drawable.sb_ic_schedule)

        OfferStatus.Withdrawn -> StatusTag(stringResource(R.string.history_withdrawn), TagTone.Neutral, DsR.drawable.sb_ic_undo)
    }
}

@Composable
fun docTitle(d: DocumentOut): String = when (d.type) {
    "credit_note" -> stringResource(R.string.doc_credit_note, d.number)
    "invoice" -> stringResource(R.string.doc_invoice, d.number)
    "clearance_bill" -> stringResource(R.string.doc_clearance_bill, d.number)
    else -> stringResource(R.string.doc_brand_claim, d.number)
}

/** One draft's PDF, drawn on the phone. */
@Composable
fun DocumentRoute(onBack: () -> Unit, vm: DocumentViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    DocumentScreen(ui, onBack, onWidth = vm::load)
}

@Composable
fun DocumentScreen(ui: DocumentUi, onBack: () -> Unit, onWidth: (Int) -> Unit) {
    val spacing = StockbridgeTheme.spacing
    Scaffold(topBar = { SbTopBar(stringResource(R.string.doc_title), onBack = onBack) }) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .onSizeChanged { onWidth(it.width) }
                .verticalScroll(rememberScrollState())
                .padding(spacing.gutter),
            verticalArrangement = Arrangement.spacedBy(spacing.m)
        ) {
            Text(stringResource(R.string.doc_draft_note), style = MaterialTheme.typography.bodyLarge)
            when (ui) {
                DocumentUi.Loading -> LoadingState()

                DocumentUi.Failed -> ErrorState(stringResource(R.string.doc_error_title), stringResource(R.string.offer_error_body))

                is DocumentUi.Ready ->
                    ui.pages.forEachIndexed { i, page ->
                        Text(stringResource(R.string.doc_page, i + 1, ui.pages.size), style = MaterialTheme.typography.bodyMedium)
                        Image(
                            page.asImageBitmap(),
                            contentDescription = stringResource(R.string.doc_page, i + 1, ui.pages.size),
                            contentScale = ContentScale.FillWidth,
                            modifier = Modifier.fillMaxWidth().wrapContentHeight()
                        )
                    }
            }
        }
    }
}
