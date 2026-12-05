package com.teamterra.stockbridge.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import com.teamterra.stockbridge.core.designsystem.R
import androidx.compose.ui.unit.dp
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeShapeTokens
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme

/**
 * The ledger page (design v2): the paper ground, faint ruled lines, and the one munim-red margin rule per page.
 * Content goes right of the margin: pad it with [LedgerMargin.contentStart].
 */
@Composable
fun Modifier.ledgerPaper(): Modifier {
    val ground = MaterialTheme.colorScheme.background
    val rule = StockbridgeTheme.colors.rule.copy(alpha = RULE_ALPHA)
    val margin = StockbridgeTheme.colors.munim.copy(alpha = MARGIN_ALPHA)
    return background(ground).drawBehind {
        val pitch = LedgerMargin.rulePitch.toPx()
        val hair = LedgerMargin.hairline.toPx()
        var y = pitch
        while (y < size.height) {
            drawLine(rule, Offset(0f, y), Offset(size.width, y), hair)
            y += pitch
        }
        val x = LedgerMargin.marginX.toPx()
        drawLine(margin, Offset(x, 0f), Offset(x, size.height), hair)
    }
}

/** Where the ledger's lines and margin sit. */
object LedgerMargin {
    val rulePitch = 32.dp
    val hairline = 1.dp
    val marginX = 20.dp

    /** Start padding that keeps content clear of the margin rule. */
    val contentStart = 32.dp
}

/** A white chit on the ledger: a bill, an offer, a consent. Thin ruled edge, no shadow, no accent bar. */
@Composable
fun PaperChit(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val spacing = StockbridgeTheme.spacing
    Surface(
        color = StockbridgeTheme.colors.card,
        contentColor = StockbridgeTheme.colors.ink,
        shape = StockbridgeShapeTokens.card,
        border = BorderStroke(LedgerMargin.hairline, StockbridgeTheme.colors.rule),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(spacing.l), content = content)
    }
}

private const val RULE_ALPHA = 0.55f
private const val MARGIN_ALPHA = 0.7f

@StockbridgePreviews
@Composable
private fun PaperPreview() {
    com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme {
        Column(Modifier.ledgerPaper().padding(start = LedgerMargin.contentStart, end = 16.dp, top = 16.dp, bottom = 48.dp)) {
            PaperChit { Text(stringResource(R.string.sb_catalogue_shop), style = MaterialTheme.typography.titleLarge) }
        }
    }
}
