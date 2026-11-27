// API models generated from backend/openapi.json (scripts/gen-api-clients.sh). Never edit them by hand.
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.teamterra.stockbridge.core.model"
    compileSdk = libs.versions.compileSdk.get().toInt()
    compileSdkMinor = libs.versions.compileSdkMinor.get().toInt()

    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
    }
}

dependencies {
    api(libs.kotlinx.serialization.json)
}
