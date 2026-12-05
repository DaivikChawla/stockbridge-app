package com.teamterra.stockbridge.core.designsystem.component

import androidx.compose.foundation.layout.height
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.teamterra.stockbridge.core.designsystem.R
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme

/** The st-bridge wordmark, in ink (paper on the dark theme). */
@Composable
fun Wordmark(modifier: Modifier = Modifier, height: Dp = 28.dp) {
    Icon(
        painter = painterResource(R.drawable.sb_wordmark),
        contentDescription = stringResource(R.string.sb_wordmark),
        tint = StockbridgeTheme.colors.ink,
        modifier = modifier.height(height),
    )
}
