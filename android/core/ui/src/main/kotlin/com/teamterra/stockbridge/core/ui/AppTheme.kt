package com.teamterra.stockbridge.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.teamterra.stockbridge.core.data.settings.ThemeMode
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme

/** Resolves the saved theme choice. Dynamic colour stays off: the brand colours carry meaning. */
@Composable
fun isDarkTheme(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.System -> isSystemInDarkTheme()
    ThemeMode.Light -> false
    ThemeMode.Dark -> true
}

/**
 * The app's theme, over the app's own paper. Navigation's cross-fade draws two half-see-through pages for a moment;
 * without a ground of our own the window showed through, grey or dark when the phone's theme differs from the app's
 * (Amogh's phone test, task 32b). Only the ground is painted: no motion changes here.
 */
@Composable
fun StockbridgeAppTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    StockbridgeTheme(darkTheme = isDarkTheme(mode)) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), propagateMinConstraints = true) {
            content()
        }
    }
}
