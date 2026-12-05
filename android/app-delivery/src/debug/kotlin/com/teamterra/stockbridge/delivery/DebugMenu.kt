package com.teamterra.stockbridge.delivery

import androidx.compose.runtime.Composable
import com.teamterra.stockbridge.feature.debug.DebugScreen

/** Debug and demo builds: the debug menu (environment, Simulated demo mode, demo sign-in, event log). */
val DebugMenu: (@Composable (onBack: () -> Unit) -> Unit)? = { onBack -> DebugScreen(onBack) }
