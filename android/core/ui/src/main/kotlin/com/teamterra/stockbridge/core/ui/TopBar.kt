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
import androidx.compose.ui.unit.dp
import com.teamterra.stockbridge.core.designsystem.R as DsR
import com.teamterra.stockbridge.core.designsystem.component.LedgerMargin

/** The small top app bar: title, back when there is somewhere to go back to, and actions. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SbTopBar(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    TopAppBar(
        title = {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                modifier = if (onBack == null) Modifier.padding(start = LedgerMargin.contentStart - TOP_BAR_INSET) else Modifier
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

private val TOP_BAR_INSET = 16.dp
