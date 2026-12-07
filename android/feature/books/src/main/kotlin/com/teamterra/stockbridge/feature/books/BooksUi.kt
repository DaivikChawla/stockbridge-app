package com.teamterra.stockbridge.feature.books

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import com.teamterra.stockbridge.core.designsystem.R as DsR
import com.teamterra.stockbridge.core.designsystem.component.StepperShapes
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.designsystem.theme.tabularFigures
import com.teamterra.stockbridge.feature.counter.ui.ShopZone
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** "Thu 10 Dec" in the app's language (Latin digits). */
@Composable
fun dayLabel(day: LocalDate): String = DateTimeFormatter.ofPattern("EEE d MMM", LocalConfiguration.current.locales[0]).format(day)

/** "3 Dec" for a moment, on the shop's own calendar (IST). */
@Composable
fun dateLabel(at: Instant): String = DateTimeFormatter.ofPattern("d MMM", LocalConfiguration.current.locales[0]).format(at.atZone(ShopZone))

/** A label over a big tabular number: the ledger's totals. */
@Composable
fun Figure(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(StockbridgeTheme.spacing.xxs)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = StockbridgeTheme.colors.inkSoft)
        Text(value, style = MaterialTheme.typography.titleLarge.tabularFigures())
    }
}

/** Minus, the count, plus: 48 dp each, with the item's name in the TalkBack labels. */
@Composable
fun Stepper(
    value: Int,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    minusLabel: String,
    plusLabel: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val spacing = StockbridgeTheme.spacing
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
        FilledTonalIconButton(
            shapes = StepperShapes,
            onClick = onMinus,
            enabled = enabled && value > 0,
            modifier = Modifier.size(spacing.touchTarget)
        ) {
            Icon(painterResource(DsR.drawable.sb_ic_remove), contentDescription = minusLabel)
        }
        Text(
            value.toString(),
            style = MaterialTheme.typography.titleLarge.tabularFigures(),
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = spacing.xxl)
        )
        FilledTonalIconButton(shapes = StepperShapes, onClick = onPlus, enabled = enabled, modifier = Modifier.size(spacing.touchTarget)) {
            Icon(painterResource(DsR.drawable.sb_ic_add), contentDescription = plusLabel)
        }
    }
}
