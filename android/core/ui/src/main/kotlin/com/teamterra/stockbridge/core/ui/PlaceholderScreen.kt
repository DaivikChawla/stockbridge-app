package com.teamterra.stockbridge.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.teamterra.stockbridge.core.designsystem.component.EmptyState
import com.teamterra.stockbridge.core.designsystem.component.StockbridgePreviews
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme

/**
 * Stands in for a screen until its prompt builds it: the screen's name, what it will do, and which prompt builds it.
 * Every destination in the navigation graph starts as one of these.
 */
@Composable
fun PlaceholderScreen(title: String, purpose: String, prompt: Int, onBack: (() -> Unit)?, modifier: Modifier = Modifier) {
    Scaffold(modifier = modifier, topBar = { SbTopBar(title, onBack) }) { padding ->
        Column(
            Modifier.padding(padding).padding(StockbridgeTheme.spacing.gutter),
            verticalArrangement = Arrangement.spacedBy(StockbridgeTheme.spacing.m),
        ) {
            Text(purpose, style = MaterialTheme.typography.bodyLarge)
            EmptyState(
                title = stringResource(R.string.ui_placeholder_title),
                body = stringResource(R.string.ui_placeholder_body, prompt),
            )
        }
    }
}

@StockbridgePreviews
@Composable
private fun PlaceholderPreview() {
    StockbridgeTheme {
        PlaceholderScreen(
            title = stringResource(R.string.ui_back),
            purpose = stringResource(R.string.ui_placeholder_title),
            prompt = 22,
            onBack = {},
        )
    }
}
