package com.teamterra.stockbridge.feature.books.distributor

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.semantics.Role
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.teamterra.stockbridge.core.designsystem.component.EmptyState
import com.teamterra.stockbridge.core.designsystem.component.ErrorState
import com.teamterra.stockbridge.core.designsystem.component.LedgerMargin
import com.teamterra.stockbridge.core.designsystem.component.LoadingState
import com.teamterra.stockbridge.core.designsystem.component.PaperChit
import com.teamterra.stockbridge.core.designsystem.component.StockbridgePreviews
import com.teamterra.stockbridge.core.designsystem.component.formatRupees
import com.teamterra.stockbridge.core.designsystem.component.ledgerPaper
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.designsystem.theme.tabularFigures
import com.teamterra.stockbridge.core.model.api.CatalogueItemOut
import com.teamterra.stockbridge.core.model.api.DocumentOut
import com.teamterra.stockbridge.core.model.api.ReorderLine
import com.teamterra.stockbridge.core.model.api.ReorderOut
import com.teamterra.stockbridge.core.ui.SbTopBar
import com.teamterra.stockbridge.feature.books.R
import com.teamterra.stockbridge.feature.books.dateLabel
import com.teamterra.stockbridge.feature.books.dayLabel
import com.teamterra.stockbridge.feature.counter.ui.packPhoto
import java.time.LocalDate
import java.time.OffsetDateTime

@Composable
fun DistributorsRoute(onBack: () -> Unit, openDocument: (String) -> Unit) {
    val vm: DistributorsViewModel = hiltViewModel()
    val ui by vm.ui.collectAsStateWithLifecycle()
    DistributorsScreen(ui, onBack = onBack, onRetry = vm::load, openDocument = openDocument)
}

@Composable
fun DistributorsScreen(ui: DistributorsUi, onBack: () -> Unit, onRetry: () -> Unit, openDocument: (String) -> Unit) {
    val spacing = StockbridgeTheme.spacing
    Scaffold(topBar = { SbTopBar(stringResource(R.string.books_dist_title), onBack = onBack) }) { padding ->
        val list = rememberLazyListState()
        Column(Modifier.padding(padding).fillMaxSize().ledgerPaper(list)) {
            val statePad = Modifier.padding(start = LedgerMargin.contentStart, end = spacing.gutter, top = spacing.l, bottom = spacing.l)
            when (ui.load) {
                DistributorsLoad.Loading -> LoadingState(statePad)

                DistributorsLoad.OwnerOnly ->
                    EmptyState(stringResource(R.string.books_dist_title), stringResource(R.string.books_dist_owner_only), statePad)

                DistributorsLoad.Failed ->
                    ErrorState(
                        stringResource(R.string.books_couldnt_load),
                        stringResource(R.string.books_couldnt_load_body),
                        statePad,
                        onRetry = onRetry
                    )

                DistributorsLoad.Ready -> LazyColumn(
                    state = list,
                    contentPadding = PaddingValues(
                        start = LedgerMargin.contentStart,
                        end = spacing.gutter,
                        top = spacing.l,
                        bottom = spacing.xxl
                    ),
                    verticalArrangement = Arrangement.spacedBy(spacing.m)
                ) {
                    item(key = "who") { WhoCard(ui) }
                    orders(ui.orders)
                    returns(ui.documents, openDocument)
                    products(ui.products)
                }
            }
        }
    }
}

@Composable
private fun WhoCard(ui: DistributorsUi) {
    PaperChit(Modifier.fillMaxWidth()) {
        Text(ui.name ?: stringResource(R.string.books_dist_unnamed), style = MaterialTheme.typography.titleLarge)
        Text(
            stringResource(R.string.books_dist_supplies),
            style = MaterialTheme.typography.bodyMedium,
            color = StockbridgeTheme.colors.inkSoft
        )
        ui.products?.let {
            Text(
                stringResource(R.string.books_dist_products_count, it.size),
                style = MaterialTheme.typography.bodyMedium.tabularFigures(),
                color = StockbridgeTheme.colors.inkSoft
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = StockbridgeTheme.spacing.s))
}

@Composable
private fun Note(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = StockbridgeTheme.colors.inkSoft)
}

private fun LazyListScope.orders(orders: List<ReorderOut>?) {
    item(key = "orders_title") { SectionTitle(stringResource(R.string.books_dist_orders_title)) }
    when {
        orders == null -> item(key = "orders_failed") { Note(stringResource(R.string.books_dist_part_failed)) }
        orders.isEmpty() -> item(key = "orders_empty") { Note(stringResource(R.string.books_dist_orders_empty)) }
        else -> items(orders, key = { "order_" + it.id }) { OrderChit(it) }
    }
}

@Composable
private fun OrderChit(order: ReorderOut) {
    val spacing = StockbridgeTheme.spacing
    val day = runCatching { LocalDate.parse(order.forOn) }.getOrNull()
    PaperChit(Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.books_dist_order_day, day?.let { dayLabel(it) } ?: order.forOn),
            style = MaterialTheme.typography.titleSmall
        )
        Spacer(Modifier.size(spacing.xs))
        order.lines.filter { it.qty > 0 }.forEach { OrderLineRow(it) }
        Spacer(Modifier.size(spacing.xs))
        Text(
            stringResource(R.string.books_dist_order_total, formatRupees(order.totalPaise.toLong())),
            style = MaterialTheme.typography.titleSmall.tabularFigures()
        )
    }
}

@Composable
private fun OrderLineRow(line: ReorderLine) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.books_dist_order_line, line.qty, line.name),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Text(formatRupees(line.amountPaise.toLong()), style = MaterialTheme.typography.bodyMedium.tabularFigures())
    }
}

private fun LazyListScope.returns(documents: List<DocumentOut>?, openDocument: (String) -> Unit) {
    item(key = "returns_title") { SectionTitle(stringResource(R.string.books_dist_returns_title)) }
    when {
        documents == null -> item(key = "returns_failed") { Note(stringResource(R.string.books_dist_part_failed)) }
        documents.isEmpty() -> item(key = "returns_empty") { Note(stringResource(R.string.books_dist_returns_empty)) }
        else -> items(documents, key = { "doc_" + it.id }) { DocumentRow(it, openDocument) }
    }
}

@Composable
private fun DocumentRow(doc: DocumentOut, openDocument: (String) -> Unit) {
    val spacing = StockbridgeTheme.spacing
    val at = runCatching { OffsetDateTime.parse(doc.createdAt).toInstant() }.getOrNull()
    val open = stringResource(R.string.books_dist_open_doc, doc.number)
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = spacing.touchTarget)
            .clickable(onClickLabel = open, role = Role.Button) { openDocument(doc.id) }
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(doc.label, style = MaterialTheme.typography.bodyLarge)
                Text(
                    stringResource(R.string.books_dist_doc_meta, doc.number, at?.let { dateLabel(it) } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = StockbridgeTheme.colors.inkSoft
                )
            }
            Text(formatRupees(doc.amountPaise.toLong()), style = MaterialTheme.typography.titleSmall.tabularFigures())
        }
        HorizontalDivider(color = StockbridgeTheme.colors.rule, modifier = Modifier.padding(top = spacing.s))
    }
}

private fun LazyListScope.products(products: List<CatalogueItemOut>?) {
    item(key = "products_title") { SectionTitle(stringResource(R.string.books_dist_products_title)) }
    when {
        products == null -> item(key = "products_failed") { Note(stringResource(R.string.books_dist_part_failed)) }
        products.isEmpty() -> item(key = "products_empty") { Note(stringResource(R.string.books_dist_products_empty)) }
        else -> items(products, key = { "item_" + it.id }) { ProductRow(it) }
    }
}

@Composable
private fun ProductRow(item: CatalogueItemOut) {
    val spacing = StockbridgeTheme.spacing
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.m)) {
            packPhoto(item.id)?.let { Image(painterResource(it), contentDescription = null, modifier = Modifier.size(spacing.xxxl)) }
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.books_dist_item_name, item.name, item.pack), style = MaterialTheme.typography.bodyLarge)
                Text(item.category, style = MaterialTheme.typography.bodySmall, color = StockbridgeTheme.colors.inkSoft)
            }
            Text(
                stringResource(R.string.books_dist_mrp, formatRupees(item.mrpPaise.toLong())),
                style = MaterialTheme.typography.bodyMedium.tabularFigures()
            )
        }
        HorizontalDivider(color = StockbridgeTheme.colors.rule, modifier = Modifier.padding(top = spacing.s))
    }
}

@StockbridgePreviews
@Composable
private fun DistributorsPreview() {
    StockbridgeTheme {
        DistributorsScreen(
            DistributorsUi(
                load = DistributorsLoad.Ready,
                name = "Nandi Distributors",
                orders = listOf(
                    ReorderOut(
                        id = "o1",
                        shopId = "s1",
                        forOn = "2026-12-17",
                        lines = listOf(
                            ReorderLine(
                                itemId = "parle_g_10",
                                name = "Parle-G small",
                                qty = 30,
                                unitPricePaise = 800,
                                amountPaise = 24000,
                                source = "fresh",
                                reason = ""
                            )
                        ),
                        budgetLeftPaise = 600000,
                        totalPaise = 24000,
                        status = "sent",
                        createdAt = "2026-12-15T10:00:00+05:30"
                    )
                ),
                documents = emptyList(),
                products = listOf(
                    CatalogueItemOut(
                        id = "parle_g_10",
                        name = "Parle-G",
                        pack = "small",
                        category = "biscuits",
                        mrpPaise = 1000,
                        shelfLifeDays = 180,
                        aliases = emptyList(),
                        localNames = emptyMap(),
                        active = true
                    )
                )
            ),
            onBack = {},
            onRetry = {},
            openDocument = {}
        )
    }
}
