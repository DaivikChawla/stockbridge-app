package com.teamterra.stockbridge.core.designsystem.component

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTextRoles
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.designsystem.theme.tabularFigures

/** The agent's red hand: its judgement, in Kalam and munim red. Short notes only (12 words at most). */
@Composable
fun RedHand(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier = modifier, style = StockbridgeTextRoles.hand, color = StockbridgeTheme.colors.munim)
}

/** A lot or fold code (GD-41/A): condensed, slashed zero. */
@Composable
fun LotCode(code: String, modifier: Modifier = Modifier) {
    Text(code, modifier = modifier, style = StockbridgeTextRoles.code, color = StockbridgeTheme.colors.inkSoft)
}

/** Rupees with tabular figures and Indian grouping (₹2,160; ₹1,23,456.50). Money never bounces. */
@Composable
fun AmountText(paise: Long, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.displaySmallEmphasized) {
    Text(formatRupees(paise), modifier = modifier, style = style.tabularFigures())
}

/** An amount that changes the way a ledger does: the old figure struck in red, the new one written beside it. */
@Composable
fun RewrittenAmount(
    paise: Long,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.displaySmallEmphasized,
    key: Any? = Unit
) {
    StrikeRewrite(formatRupees(paise), modifier = modifier, style = style.tabularFigures(), key = key)
}

/** ₹ with Indian digit grouping and Latin digits in every language. Paise show only when not zero. */
fun formatRupees(paise: Long): String {
    val negative = paise < 0
    val absolute = kotlin.math.abs(paise)
    val whole = (absolute / PAISE_PER_RUPEE).toString()
    val fraction = absolute % PAISE_PER_RUPEE
    val grouped =
        if (whole.length <= LAST_GROUP) {
            whole
        } else {
            val head = whole.dropLast(LAST_GROUP)
            val tail = whole.takeLast(LAST_GROUP)
            head.reversed().chunked(2).joinToString(",").reversed() + "," + tail
        }
    val text = if (fraction == 0L) grouped else grouped + "." + fraction.toString().padStart(2, '0')
    return (if (negative) "−₹" else "₹") + text
}

private const val PAISE_PER_RUPEE = 100L
private const val LAST_GROUP = 3
