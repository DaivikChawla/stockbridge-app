package com.teamterra.stockbridge.core.ui

import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.toArgb
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeDarkColorScheme
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeLightColorScheme

/**
 * Base for both apps' single activity: AppCompat (per-app languages on Android 10 to 12), edge-to-edge, and
 * system bar icons that follow the app's own theme choice rather than the phone's.
 */
abstract class StockbridgeActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
    }

    /** Call inside setContent once the theme is known. */
    @Composable
    fun SystemBars(dark: Boolean) {
        DisposableEffect(dark) {
            val scrimLight = StockbridgeLightColorScheme.scrim.copy(alpha = SCRIM_ALPHA).toArgb()
            val scrimDark = StockbridgeDarkColorScheme.scrim.copy(alpha = SCRIM_ALPHA).toArgb()
            val transparent = android.graphics.Color.TRANSPARENT
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.auto(transparent, transparent) { dark },
                navigationBarStyle = SystemBarStyle.auto(scrimLight, scrimDark) { dark },
            )
            onDispose {}
        }
    }

    private companion object {
        const val SCRIM_ALPHA = 0.1f
    }
}
