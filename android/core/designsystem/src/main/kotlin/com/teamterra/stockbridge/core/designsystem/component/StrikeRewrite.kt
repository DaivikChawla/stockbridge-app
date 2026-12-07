package com.teamterra.stockbridge.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.teamterra.stockbridge.core.designsystem.theme.PaperMotion
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * Strike and rewrite (design v2, FINAL_DIRECTION object 3): how a ledger is corrected. When [value] changes, a
 * munim-red line is drawn through the old entry, the new one is written in beside it, and a haldi highlight sweeps
 * the new entry and fades. Nothing else moves. The first value just shows. With reduced motion the old entry is
 * struck and the new one shown at once, with no sweep. TalkBack reads only the new entry (politely, as it changes).
 */
@Composable
fun StrikeRewrite(
    value: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = LocalContentColor.current,
    /** An entry already corrected: shown struck beside [value] from the start (previews, a restored screen). */
    was: String? = null,
    /** What the entry belongs to (a customer): a new owner starts fresh, never as a correction of the last one. */
    key: Any? = Unit
) {
    val colors = StockbridgeTheme.colors
    val reduced = rememberReducedMotion()
    var shown by remember(key) { mutableStateOf(value) }
    var old by remember(key) { mutableStateOf(was) }
    val strike = remember { Animatable(1f) }
    val write = remember { Animatable(1f) }
    val sweep = remember { Animatable(0f) }
    LaunchedEffect(value) {
        if (value == shown) return@LaunchedEffect
        old = shown
        shown = value
        if (reduced) {
            strike.snapTo(1f)
            write.snapTo(1f)
            sweep.snapTo(0f)
            return@LaunchedEffect
        }
        strike.snapTo(0f)
        write.snapTo(0f)
        sweep.snapTo(1f)
        // The strike and the new entry start together, so the true figure is never hidden behind the highlight.
        coroutineScope {
            launch { strike.animateTo(1f, tween(PaperMotion.STRIKE_MS, easing = FastOutSlowInEasing)) }
            launch { write.animateTo(1f, tween(PaperMotion.REWRITE_MS, easing = FastOutSlowInEasing)) }
            launch { sweep.animateTo(0f, tween(PaperMotion.SWEEP_MS, easing = LinearEasing)) }
        }
    }
    FlowRow(
        modifier.clearAndSetSemantics {
            contentDescription = shown
            liveRegion = LiveRegionMode.Polite
        },
        horizontalArrangement = Arrangement.spacedBy(StockbridgeTheme.spacing.s),
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        old?.let {
            Text(
                it,
                style = style,
                color = color.copy(alpha = OLD_ALPHA),
                modifier =
                    Modifier.drawWithContent {
                        drawContent()
                        val y = size.height / 2
                        drawLine(colors.munim, Offset(0f, y), Offset(size.width * strike.value, y), strokeWidth = STRIKE.toPx())
                    }
            )
        }
        Text(
            shown,
            style = style,
            color = color,
            modifier =
                Modifier
                    .drawBehind { drawRect(colors.haldi.copy(alpha = SWEEP_ALPHA * sweep.value)) }
                    .graphicsLayer {
                        alpha = write.value
                        translationX = (1f - write.value) * WRITE_SHIFT.toPx()
                    }
        )
    }
}

private const val OLD_ALPHA = 0.6f
private const val SWEEP_ALPHA = 0.35f
private val STRIKE = 2.dp
private val WRITE_SHIFT = (-8).dp

@StockbridgePreviews
@Composable
private fun StrikeRewritePreview() {
    com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme {
        StrikeRewrite("₹840", style = androidx.compose.material3.MaterialTheme.typography.displaySmall, was = "₹1,240")
    }
}
