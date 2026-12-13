package com.teamterra.stockbridge.core.ui

import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.teamterra.stockbridge.core.designsystem.R as DsR
import com.teamterra.stockbridge.core.designsystem.component.LedgerMargin
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme

/** The small top app bar: title, back when there is somewhere to go back to, and actions. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SbTopBar(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    TopAppBar(
        title = {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                // Without a back arrow the title lines up with the page's text, right of the margin rule.
                modifier = if (onBack == null) Modifier.padding(start = titleInset()) else Modifier
            )
        },
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(painterResource(DsR.drawable.sb_ic_arrow_back), contentDescription = stringResource(R.string.ui_back))
                }
            }
        },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
    )
}

/** The top app bar already insets its title by the gutter; the rest reaches the ledger's content start. */
@Composable
private fun titleInset() = LedgerMargin.contentStart - StockbridgeTheme.spacing.gutter
