package com.teamterra.stockbridge.shop

import android.content.Intent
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
import com.teamterra.stockbridge.feature.stock.ui.SharedIntakeStore
import com.teamterra.stockbridge.shop.navigation.DeepLink
import com.teamterra.stockbridge.shop.navigation.ShopApp
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow

@AndroidEntryPoint
class MainActivity : StockbridgeActivity() {
    @Inject lateinit var sharedIntake: SharedIntakeStore

    private val shell: ShellViewModel by viewModels()
    private val links = MutableStateFlow<DeepLink?>(null)
    private val openSharedIntake = MutableStateFlow(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        // The splash stays until the saved theme is read, so the first frame is already in the right theme.
        installSplashScreen().setKeepOnScreenCondition { shell.settings.value == null }
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            links.value = DeepLink.parse(intent?.data)
            if (sharedIntake.handleShareIntent(this, intent)) openSharedIntake.value = true
        }
        setContent {
            val settings by shell.settings.collectAsStateWithLifecycle()
            val current = settings ?: return@setContent
            val link by links.collectAsStateWithLifecycle()
            val sharePending by openSharedIntake.collectAsStateWithLifecycle()
            SystemBars(isDarkTheme(current.theme))
            LocalNetworkAccess(current.baseUrl)
            StockbridgeAppTheme(current.theme) {
                ShopApp(
                    shell = shell,
                    link = link,
                    onLinkOpened = { links.value = null },
                    sharePending = sharePending,
                    onShareOpened = { openSharedIntake.value = false }
                )
            }
        }
    }

    /** A notification tapped or attachment shared while the app is open (singleTop). */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        DeepLink.parse(intent.data)?.let { links.value = it }
        if (sharedIntake.handleShareIntent(this, intent)) openSharedIntake.value = true
    }
}
