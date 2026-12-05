package com.teamterra.stockbridge.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.teamterra.stockbridge.core.designsystem.R
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeShapeTokens
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme

/** Status colours. A tag is always icon plus word plus colour, never colour alone. */
enum class TagTone { Success, Warning, Error, Info, Neutral }

/** A small status tag: Saved, Waiting to send, Couldn't send, 2 days left. */
@Composable
fun StatusTag(text: String, tone: TagTone, @DrawableRes icon: Int, modifier: Modifier = Modifier) {
    val c = StockbridgeTheme.colors
    val (container, content) =
        when (tone) {
            TagTone.Success -> c.successContainer to c.onSuccessContainer
            TagTone.Warning -> c.warningContainer to c.onWarningContainer
            TagTone.Error -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
            TagTone.Info -> c.infoContainer to c.onInfoContainer
            TagTone.Neutral -> MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurfaceVariant
        }
    Tag(text, icon, container, content, modifier)
}

/** The four fates of a pack (design v2). */
enum class Fate { SellsInTime, CuttingClose, WillExpire, Claim }

@Composable
fun FateTag(fate: Fate, modifier: Modifier = Modifier) {
    val c = StockbridgeTheme.colors
    when (fate) {
        Fate.SellsInTime -> Tag(stringResource(R.string.sb_fate_sells), R.drawable.sb_ic_check_circle, c.fateSells, c.onFateSells, modifier)
        Fate.CuttingClose -> Tag(stringResource(R.string.sb_fate_close), R.drawable.sb_ic_schedule, c.fateClose, c.onFateClose, modifier)
        Fate.WillExpire -> Tag(stringResource(R.string.sb_fate_expire), R.drawable.sb_ic_warning, c.fateExpire, c.onFateExpire, modifier)
        Fate.Claim -> Tag(stringResource(R.string.sb_fate_claim), R.drawable.sb_ic_description, c.fateClaim, c.onFateClaim, modifier)
    }
}

/** On every simulated input (demo payments, Tally import, WhatsApp): AGENTS.md section 5. */
@Composable
fun SimulatedTag(modifier: Modifier = Modifier) {
    StatusTag(stringResource(R.string.sb_simulated), TagTone.Info, R.drawable.sb_ic_science, modifier)
}

@Composable
private fun Tag(text: String, @DrawableRes icon: Int, container: Color, content: Color, modifier: Modifier) {
    val spacing = StockbridgeTheme.spacing
    Surface(color = container, contentColor = content, shape = StockbridgeShapeTokens.badge, modifier = modifier) {
        Row(
            modifier = Modifier.padding(horizontal = spacing.s, vertical = spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(TagIconSize))
            Text(text, style = MaterialTheme.typography.labelLarge)
        }
    }
}

private val TagIconSize = 18.dp
