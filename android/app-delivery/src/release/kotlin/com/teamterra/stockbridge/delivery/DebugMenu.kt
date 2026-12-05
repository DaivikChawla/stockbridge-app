package com.teamterra.stockbridge.delivery

import androidx.compose.runtime.Composable

/** Release builds have no debug menu. */
val DebugMenu: (@Composable (onBack: () -> Unit) -> Unit)? = null
