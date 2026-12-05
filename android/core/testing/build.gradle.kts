// Test helpers shared by the modules' unit tests: dispatcher rule, fakes and event fixtures.
plugins {
    alias(libs.plugins.stockbridge.android.library)
}

android {
    namespace = "com.teamterra.stockbridge.core.testing"
}

dependencies {
    api(projects.core.model)
    api(libs.junit)
    api(libs.kotlinx.coroutines.test)
}
