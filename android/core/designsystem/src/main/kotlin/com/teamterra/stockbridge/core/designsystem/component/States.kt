package com.teamterra.stockbridge.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.teamterra.stockbridge.core.designsystem.R
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeShapeTokens
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme

/** Says what will appear and why. */
@Composable
fun EmptyState(title: String, body: String, modifier: Modifier = Modifier, @DrawableRes icon: Int = R.drawable.sb_ic_inbox) {
    StateBlock(title, body, icon, MaterialTheme.colorScheme.surfaceContainerLow, MaterialTheme.colorScheme.onSurface, modifier)
}

/** Never blames: says what we did and what they can do. */
@Composable
fun ErrorState(title: String, body: String, modifier: Modifier = Modifier, onRetry: (() -> Unit)? = null) {
    StateBlock(
        title,
        body,
        R.drawable.sb_ic_cloud_off,
        MaterialTheme.colorScheme.errorContainer,
        MaterialTheme.colorScheme.onErrorContainer,
        modifier,
    ) {
        if (onRetry != null) StockbridgeButton(stringResource(R.string.sb_retry), onRetry, kind = ButtonKind.Text)
    }
}

/** A short wait: the M3 Expressive loading indicator (it morphs on its own; nothing else loops). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LoadingState(modifier: Modifier = Modifier) {
    val label = stringResource(R.string.sb_loading)
    Column(modifier.fillMaxWidth().padding(StockbridgeTheme.spacing.xl), horizontalAlignment = Alignment.CenterHorizontally) {
        LoadingIndicator(Modifier.semantics { contentDescription = label })
    }
}

@Composable
private fun StateBlock(
    title: String,
    body: String,
    @DrawableRes icon: Int,
    container: androidx.compose.ui.graphics.Color,
    content: androidx.compose.ui.graphics.Color,
    modifier: Modifier,
    action: @Composable () -> Unit = {},
) {
    val spacing = StockbridgeTheme.spacing
    Surface(color = container, contentColor = content, shape = StockbridgeShapeTokens.card, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(spacing.l), verticalArrangement = Arrangement.spacedBy(spacing.s)) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(spacing.xl))
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodyMedium)
            action()
        }
    }
}
