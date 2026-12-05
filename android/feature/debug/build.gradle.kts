// The debug menu: environment switch, demo mode (Simulated), demo sign-in and the event log.
// Apps add it as debugImplementation only, so release builds never contain it.
plugins {
    alias(libs.plugins.stockbridge.android.library)
    alias(libs.plugins.stockbridge.android.compose)
    alias(libs.plugins.stockbridge.hilt)
}

android {
    namespace = "com.teamterra.stockbridge.feature.debug"
}

dependencies {
    implementation(projects.core.designsystem)
    implementation(projects.core.data)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
}
