package com.teamterra.stockbridge.shop

import androidx.compose.runtime.Composable

/** Release builds have no debug menu. */
val DebugMenu: (@Composable (onBack: () -> Unit) -> Unit)? = null
