package com.teamterra.stockbridge.core.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.designsystem.theme.animatedSelectionShape

/** One destination in the bottom bar. */
data class NavItem(val label: String, @DrawableRes val icon: Int, val selected: Boolean, val onClick: () -> Unit)

/**
 * The bottom navigation bar. M3's bar draws a pill indicator, which design v2 bans, so the selected item is a
 * rounded rectangle that squares on selection (the shared selection morph), with the label always shown.
 */
@Composable
fun SbNavigationBar(items: List<NavItem>, modifier: Modifier = Modifier) {
    val spacing = StockbridgeTheme.spacing
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = modifier.fillMaxWidth()) {
        Row(
            modifier =
                Modifier
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = spacing.xs, vertical = spacing.xs)
                    .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            items.forEach { item ->
                Surface(
                    selected = item.selected,
                    onClick = item.onClick,
                    shape = animatedSelectionShape(item.selected),
                    color = if (item.selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                    contentColor =
                        if (item.selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f).heightIn(min = spacing.touchTarget).semantics { role = Role.Tab }
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = spacing.s),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(spacing.xxs)
                    ) {
                        Icon(painterResource(item.icon), contentDescription = null)
                        val type = MaterialTheme.typography
                        Text(
                            item.label,
                            style = if (item.selected) type.labelMediumEmphasized else type.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
