package com.teamterra.stockbridge.feature.counter.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import com.teamterra.stockbridge.core.designsystem.component.LedgerMargin
import com.teamterra.stockbridge.core.designsystem.component.RubberStamp
import com.teamterra.stockbridge.core.designsystem.component.StampTone
import com.teamterra.stockbridge.core.designsystem.component.formatRupees
import com.teamterra.stockbridge.core.designsystem.component.pressScale
import com.teamterra.stockbridge.core.designsystem.component.rememberReducedMotion
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeShapeTokens
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.designsystem.theme.tabularFigures
import com.teamterra.stockbridge.feature.counter.R
import com.teamterra.stockbridge.feature.counter.data.BasketLine

/** The approved pack photos (design/v2/assets/packs) for the seed items that have one. */
@DrawableRes
fun packPhoto(itemId: String): Int? = when {
    itemId.startsWith("bournvita") -> R.drawable.pack_bournvita_500g
    itemId.startsWith("bread") -> R.drawable.pack_britannia_bread_400g
    itemId.startsWith("dettol") -> R.drawable.pack_dettol_soap_75g
    itemId.startsWith("goodday") -> R.drawable.pack_good_day_cashew_20
    itemId.startsWith("horlicks") -> R.drawable.pack_horlicks_500g
    itemId.startsWith("parle_g") -> R.drawable.pack_parle_g_small
    itemId.startsWith("surf") -> R.drawable.pack_surf_excel_pouch
    itemId.startsWith("tata_salt") -> R.drawable.pack_tata_salt_1kg
    else -> null
}

/**
 * A bill chit: rounded top corners that square when it is chosen (shape morph, never a pill), and the torn
 * bottom edge of a page from a bill book.
 */
private class ChitShape(private val corner: Dp, private val tooth: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = with(density) { corner.toPx() }.coerceAtMost(size.minDimension / 2)
        val t = with(density) { tooth.toPx() }
        val bottom = size.height - t
        val path =
            Path().apply {
                moveTo(0f, r)
                quadraticTo(0f, 0f, r, 0f)
                lineTo(size.width - r, 0f)
                quadraticTo(size.width, 0f, size.width, r)
                lineTo(size.width, bottom)
                var x = size.width
                var down = true
                while (x > 0f) {
                    x = (x - t).coerceAtLeast(0f)
                    lineTo(x, if (down) size.height else bottom)
                    down = !down
                }
                close()
            }
        return Outline.Generic(path)
    }
}

@Composable
private fun chitShape(selected: Boolean): Shape {
    val corner by animateDpAsState(
        if (selected) StockbridgeShapeTokens.selectionSelectedCorner else StockbridgeShapeTokens.selectionRestCorner,
        MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "chitCorner"
    )
    return ChitShape(corner, StockbridgeTheme.spacing.s)
}

/** How a basket chit is shown: waiting for a tap, chosen (saving), set aside, or paid. */
enum class ChitState { Open, Chosen, SetAside, Paid }

/** One basket for the payment, with its lines, the line that differs highlighted, and the total. */
@Composable
fun BasketChit(
    title: String,
    lines: List<BasketLine>,
    labelOf: (String) -> String,
    state: ChitState,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    totalPaise: Long? = lines.takeIf { l -> l.all { it.amountPaise != null } }?.sumOf { it.amountPaise ?: 0 }
) {
    val spacing = StockbridgeTheme.spacing
    val colors = StockbridgeTheme.colors
    val reduced = rememberReducedMotion()
    val aside = state == ChitState.SetAside
    val alpha by animateFloatAsState(
        if (aside) SET_ASIDE_ALPHA else 1f,
        MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "chitAlpha"
    )
    val scale by animateFloatAsState(
        if (aside &&
            !reduced
        ) {
            SET_ASIDE_SCALE
        } else {
            1f
        },
        MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "chitScale"
    )
    val chosen = state == ChitState.Chosen || state == ChitState.Paid
    val photo = lines.firstOrNull { it.differs }?.let { packPhoto(it.itemId) } ?: lines.firstNotNullOfOrNull { packPhoto(it.itemId) }
    val resources = LocalContext.current.resources
    val description =
        stringResource(
            R.string.counter_basket_desc,
            title,
            totalPaise?.let(::formatRupees).orEmpty(),
            lines.joinToString(", ") { resources.getString(R.string.counter_line, it.qty, labelOf(it.itemId)) }
        )
    val content: @Composable () -> Unit = {
        Box {
            Column(Modifier.padding(start = spacing.s, end = spacing.s, top = spacing.m, bottom = spacing.l)) {
                Row(verticalAlignment = Alignment.Top) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    photo?.let { Image(painterResource(it), contentDescription = null, modifier = Modifier.size(spacing.xxxl)) }
                }
                Spacer(Modifier.height(spacing.s))
                lines.forEach { line ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .then(
                                if (line.differs) {
                                    Modifier.background(colors.munim.copy(alpha = HIGHLIGHT_ALPHA), StockbridgeShapeTokens.badge)
                                } else {
                                    Modifier
                                }
                            ).padding(horizontal = spacing.xs, vertical = spacing.xxs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (line.qty >
                                1
                            ) {
                                stringResource(R.string.counter_chit_line, labelOf(line.itemId), line.qty)
                            } else {
                                labelOf(line.itemId)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (line.differs) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.width(spacing.xs))
                        Text(line.amountPaise?.let(::formatRupees).orEmpty(), style = MaterialTheme.typography.bodyMedium.tabularFigures())
                    }
                }
                Spacer(Modifier.height(spacing.s))
                HorizontalDivider(thickness = LedgerMargin.hairline, color = colors.ink)
                Spacer(Modifier.height(spacing.xxs))
                HorizontalDivider(thickness = LedgerMargin.hairline, color = colors.ink)
                Row(Modifier.padding(top = spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.counter_total),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        totalPaise?.let(::formatRupees).orEmpty(),
                        style = MaterialTheme.typography.titleLarge.tabularFigures(),
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
            when (state) {
                ChitState.Paid -> RubberStamp(
                    stringResource(R.string.counter_stamp_paid),
                    StampTone.Yes,
                    Modifier.align(Alignment.Center),
                    land = true
                )

                ChitState.Chosen -> RubberStamp(
                    stringResource(R.string.counter_saving),
                    StampTone.Waiting,
                    Modifier.align(Alignment.Center)
                )

                else -> Unit
            }
        }
    }
    val shape = chitShape(chosen)
    val border = BorderStroke(if (chosen) LedgerMargin.hairline * 2 else LedgerMargin.hairline, if (chosen) colors.ink else colors.rule)
    val m =
        modifier
            .graphicsLayer {
                this.alpha = alpha
                scaleX = scale
                scaleY = scale
            }.semantics(mergeDescendants = true) {
                contentDescription = description
                selected = chosen
                if (onClick != null) role = Role.Button
            }
    if (onClick != null && state == ChitState.Open) {
        val source = remember { MutableInteractionSource() }
        Surface(
            onClick = onClick,
            shape = shape,
            color = colors.card,
            contentColor = colors.ink,
            border = border,
            modifier = m.pressScale(source),
            interactionSource = source
        ) {
            content()
        }
    } else {
        Surface(shape = shape, color = colors.card, contentColor = colors.ink, border = border, modifier = m) { content() }
    }
}

/** Two chits side by side when they fit; stacked at large font sizes so the chit never breaks. */
@Composable
fun ChitRow(stacked: Boolean, count: Int, chit: @Composable (index: Int, modifier: Modifier) -> Unit) {
    val spacing = StockbridgeTheme.spacing
    if (stacked || count > 2) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.m)) { repeat(count) { chit(it, Modifier.fillMaxWidth()) } }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.m)) { repeat(count) { chit(it, Modifier.weight(1f)) } }
    }
}

private const val SET_ASIDE_ALPHA = 0.35f
private const val SET_ASIDE_SCALE = 0.94f
private const val HIGHLIGHT_ALPHA = 0.16f
