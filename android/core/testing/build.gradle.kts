// Test helpers shared by the modules' unit tests: fakes, the dispatcher rule and event fixtures.
plugins {
    alias(libs.plugins.stockbridge.android.library)
}

android {
    namespace = "com.teamterra.stockbridge.core.testing"
}

dependencies {
    api(projects.core.model)
    api(projects.core.network)
    api(libs.junit)
    api(libs.kotlinx.coroutines.test)
}
