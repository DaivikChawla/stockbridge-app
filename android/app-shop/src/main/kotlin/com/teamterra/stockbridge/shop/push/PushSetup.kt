package com.teamterra.stockbridge.shop.push

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.teamterra.stockbridge.shop.BuildConfig

/**
 * Firebase for push, started by hand from the BuildConfig fields the build read from the git-ignored
 * google-services.json (ADR-029). With no file the fields are empty, nothing starts, and every Firebase call is skipped.
 */
object PushSetup {
    @Volatile var configured: Boolean = false
        private set

    fun init(context: Context) {
        if (BuildConfig.FIREBASE_APP_ID.isBlank()) return
        if (FirebaseApp.getApps(context).isEmpty()) {
            val options =
                FirebaseOptions
                    .Builder()
                    .setApplicationId(BuildConfig.FIREBASE_APP_ID)
                    .setApiKey(BuildConfig.FIREBASE_API_KEY)
                    .setProjectId(BuildConfig.FIREBASE_PROJECT_ID)
                    .setGcmSenderId(BuildConfig.FIREBASE_SENDER_ID)
                    .build()
            FirebaseApp.initializeApp(context, options)
        }
        configured = true
    }
}
