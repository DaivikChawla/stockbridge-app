plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.teamterra.stockbridge.core.testing"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
    }
}
