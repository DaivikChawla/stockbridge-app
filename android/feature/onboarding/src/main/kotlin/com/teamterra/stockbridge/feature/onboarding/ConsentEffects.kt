package com.teamterra.stockbridge.feature.onboarding

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext

/**
 * What a saved consent unlocks on the phone. Called only after the owner's Yes is stored on the server; never
 * before (the Compose test in ConsentGatingTest holds this).
 */
interface ConsentEffects {
    /** Android's microphone permission dialog. Nothing records in onboarding. */
    fun requestMicrophone()

    /** Android's notification-access list, where the owner turns on Stockbridge's payment-alert listener. */
    fun openPaymentAlertSettings()
}

val LocalConsentEffects = staticCompositionLocalOf<ConsentEffects> { NoConsentEffects }

object NoConsentEffects : ConsentEffects {
    override fun requestMicrophone() = Unit

    override fun openPaymentAlertSettings() = Unit
}

@Composable
fun rememberConsentEffects(): ConsentEffects {
    val context = LocalContext.current
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    return remember(context, micLauncher) {
        object : ConsentEffects {
            override fun requestMicrophone() = micLauncher.launch(Manifest.permission.RECORD_AUDIO)

            override fun openPaymentAlertSettings() {
                val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                try {
                    context.startActivity(intent)
                } catch (_: ActivityNotFoundException) {
                    context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
        }
    }
}
