plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.teamterra.stockbridge.core.network"
    compileSdk = libs.versions.compileSdk.get().toInt()
    compileSdkMinor = libs.versions.compileSdkMinor.get().toInt()

    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
    }
}
