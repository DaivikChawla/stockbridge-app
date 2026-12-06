package com.teamterra.stockbridge.core.ui

import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import com.teamterra.stockbridge.core.designsystem.component.ButtonKind
import com.teamterra.stockbridge.core.designsystem.component.StockbridgeButton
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
                navigationBarStyle = SystemBarStyle.auto(scrimLight, scrimDark) { dark }
            )
            onDispose {}
        }
    }

    /**
     * Android 17 blocks local-network traffic for apps that target it unless ACCESS_LOCAL_NETWORK is granted. Debug
     * and demo builds declare it (release does not) and ask once, only while the server is plain HTTP on the LAN or
     * the emulator host. Call inside setContent with the current server.
     */
    @Composable
    fun LocalNetworkAccess(baseUrl: String) {
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
        LocalNetworkRationale(
            needed = !askedLocalNetwork && remember(baseUrl) { needsLocalNetwork(baseUrl) },
            key = baseUrl,
            onAnswer = { goOn ->
                // Once per process, and only when the owner answers: a rotation or a language switch recreates the
                // activity with the dialog still up, so the guard must not be set when it merely opens.
                askedLocalNetwork = true
                if (goOn) launcher.launch(LOCAL_NETWORK)
            }
        )
    }

    private fun needsLocalNetwork(baseUrl: String): Boolean {
        if (Build.VERSION.SDK_INT < LOCAL_NETWORK_SDK || !baseUrl.startsWith("http://")) return false
        if (checkSelfPermission(LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED) return false
        val requested =
            packageManager.getPackageInfo(packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty()
        return LOCAL_NETWORK in requested
    }

    private companion object {
        @Volatile var askedLocalNetwork = false
        const val SCRIM_ALPHA = 0.1f
        const val LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"
        const val LOCAL_NETWORK_SDK = 37
    }
}

/**
 * Android's own words for the local-network permission ("find, connect to, and determine the relative position of
 * nearby devices") read oddly on a first launch: one line first says why (S24 run, 5 Dec). Debug and demo builds only.
 * The open flag survives recreation ([rememberSaveable]); [onAnswer] runs only on the owner's Continue (true) or
 * Not now / dismiss (false).
 */
@Composable
internal fun LocalNetworkRationale(needed: Boolean, key: String, onAnswer: (Boolean) -> Unit) {
    var explain by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(key, needed) {
        if (needed) explain = true
    }
    if (!explain) return
    AlertDialog(
        onDismissRequest = {
            explain = false
            onAnswer(false)
        },
        text = { Text(stringResource(R.string.ui_local_network_why)) },
        confirmButton = {
            StockbridgeButton(stringResource(R.string.ui_local_network_continue), {
                explain = false
                onAnswer(true)
            })
        },
        dismissButton = {
            StockbridgeButton(stringResource(R.string.ui_local_network_not_now), {
                explain = false
                onAnswer(false)
            }, kind = ButtonKind.Text)
        }
    )
}
