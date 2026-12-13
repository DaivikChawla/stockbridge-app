package com.teamterra.stockbridge.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.teamterra.stockbridge.core.designsystem.R
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeShapeTokens
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme

/**
 * The ledger page (design v2): the paper ground, faint ruled lines, and the one munim-red margin rule per page.
 * Content goes right of the margin: pad it with [LedgerMargin.contentStart].
 *
 * Put it on the page's outer container, which fills the screen, so the lines cover the whole page however short its
 * content is. This form is for a page that does not scroll; a page that scrolls passes its state, so the lines move
 * with the content while the red margin stays.
 */
@Composable
fun Modifier.ledgerPaper(): Modifier = ledgerPaper { 0f }

/** A page that scrolls as one column: the lines move with it. */
@Composable
fun Modifier.ledgerPaper(scroll: ScrollState): Modifier = ledgerPaper { scroll.value.toFloat() }

/**
 * A lazy list: the lines move with its items. Items differ in height, so the distance scrolled is followed from one
 * frame to the next by an item visible in both ([LedgerAnchor]) rather than worked out from item heights.
 */
@Composable
fun Modifier.ledgerPaper(list: LazyListState): Modifier {
    val anchor = remember(list) { LedgerAnchor() }
    return ledgerPaper { pitch -> anchor.scrolled(list.layoutInfo, list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset, pitch) }
}

/**
 * [scrolled] is read only while drawing, given the line pitch in pixels: a scroll redraws the lines and never
 * recomposes the page.
 */
@Composable
private fun Modifier.ledgerPaper(scrolled: (pitch: Float) -> Float): Modifier {
    val ground = MaterialTheme.colorScheme.background
    val rule = StockbridgeTheme.colors.rule.copy(alpha = RULE_ALPHA)
    val margin = StockbridgeTheme.colors.munim.copy(alpha = MARGIN_ALPHA)
    val statusTop = WindowInsets.statusBars.getTop(LocalDensity.current).toFloat()
    return background(ground).drawBehind {
        val pitch = LedgerMargin.rulePitch.toPx()
        val hair = LedgerMargin.hairline.toPx()
        var y = pitch - ruleShift(scrolled(pitch), pitch)
        while (y < statusTop) y += pitch
        while (y < size.height) {
            drawLine(rule, Offset(0f, y), Offset(size.width, y), hair)
            y += pitch
        }
        val x = LedgerMargin.marginX.toPx()
        drawLine(margin, Offset(x, statusTop), Offset(x, size.height), hair)
    }
}

/** How far up the first rule sits for [scrolled] pixels of scrolling, always within one pitch. */
internal fun ruleShift(scrolled: Float, pitch: Float): Float = ((scrolled % pitch) + pitch) % pitch

/**
 * Follows how far a lazy list has scrolled, in pixels modulo the line pitch, from the items it shows.
 * - At the top of the list the answer is exact: the first item's offset.
 * - Further down, the first item visible in this frame and the last moves by exactly the distance scrolled, whatever
 *   the heights of the items around it. The first one is used: items added or removed below it don't move it.
 * - When no item is in both frames (a jump to far away), the lines keep their place: nothing on screen to follow.
 *
 * Plain fields, no snapshot state: it is read and written while drawing only.
 */
class LedgerAnchor {
    private var keys: List<Any> = emptyList()
    private var offsets: IntArray = IntArray(0)
    private var phase = 0f

    fun scrolled(info: LazyListLayoutInfo, firstIndex: Int, firstOffset: Int, pitch: Float): Float {
        val items = info.visibleItemsInfo
        return step(List(items.size) { items[it].key }, IntArray(items.size) { items[it].offset }, firstIndex, firstOffset, pitch)
    }

    /** One frame: the visible items' keys and offsets, top first. */
    fun step(nowKeys: List<Any>, nowOffsets: IntArray, firstIndex: Int, firstOffset: Int, pitch: Float): Float {
        phase =
            if (firstIndex == 0) {
                ruleShift(firstOffset.toFloat(), pitch)
            } else {
                val shared = nowKeys.indexOfFirst { it in keys }
                if (shared < 0) phase else ruleShift(phase + offsets[keys.indexOf(nowKeys[shared])] - nowOffsets[shared], pitch)
            }
        keys = nowKeys
        offsets = nowOffsets
        return phase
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

private const val RULE_ALPHA = 0.28f
private const val MARGIN_ALPHA = 0.55f

@StockbridgePreviews
@Composable
private fun PaperPreview() {
    com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme {
        Column(Modifier.ledgerPaper().padding(start = LedgerMargin.contentStart, end = 16.dp, top = 16.dp, bottom = 48.dp)) {
            PaperChit { Text(stringResource(R.string.sb_catalogue_shop), style = MaterialTheme.typography.titleLarge) }
        }
    }
}
