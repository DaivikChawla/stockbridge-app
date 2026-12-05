package com.teamterra.stockbridge.delivery

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.teamterra.stockbridge.core.ui.ShellViewModel
import com.teamterra.stockbridge.core.ui.StockbridgeActivity
import com.teamterra.stockbridge.core.ui.StockbridgeAppTheme
import com.teamterra.stockbridge.core.ui.isDarkTheme
import com.teamterra.stockbridge.delivery.navigation.DeliveryApp
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : StockbridgeActivity() {
    private val shell: ShellViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        // The splash stays until the saved theme is read, so the first frame is already in the right theme.
        installSplashScreen().setKeepOnScreenCondition { shell.settings.value == null }
        super.onCreate(savedInstanceState)
        setContent {
            val settings by shell.settings.collectAsStateWithLifecycle()
            val current = settings ?: return@setContent
            SystemBars(isDarkTheme(current.theme))
            LocalNetworkAccess(current.baseUrl)
            StockbridgeAppTheme(current.theme) { DeliveryApp(shell) }
        }
    }
}
