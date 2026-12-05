package com.teamterra.stockbridge.core.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import com.teamterra.stockbridge.core.data.settings.ThemeMode
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme

/** Resolves the saved theme choice. Dynamic colour stays off: the brand colours carry meaning. */
@Composable
fun isDarkTheme(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.System -> isSystemInDarkTheme()
    ThemeMode.Light -> false
    ThemeMode.Dark -> true
}

@Composable
fun StockbridgeAppTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    StockbridgeTheme(darkTheme = isDarkTheme(mode), content = content)
}
