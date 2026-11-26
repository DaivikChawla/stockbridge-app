plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.teamterra.stockbridge.core.model"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
    }
}
