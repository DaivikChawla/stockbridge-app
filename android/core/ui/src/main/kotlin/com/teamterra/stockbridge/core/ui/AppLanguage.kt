package com.teamterra.stockbridge.core.ui

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

/** The app's own language (Android per-app languages; AppCompat stores it on Android 10 to 12). English first. */
enum class AppLanguage(val tag: String) {
    English("en"),
    Hindi("hi")
    ;

    companion object {
        fun current(): AppLanguage {
            // No app language chosen yet: the app follows the phone, so show the phone's language as selected.
            val tag = AppCompatDelegate.getApplicationLocales()[0]?.language ?: LocaleListCompat.getDefault()[0]?.language
            return entries.firstOrNull { it.tag == tag } ?: English
        }

        fun set(language: AppLanguage) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(language.tag))
        }
    }
}
