// Shell pieces both apps share: settings (language, theme), screen placeholders, the top bar and the connection status.
plugins {
    alias(libs.plugins.stockbridge.android.library)
    alias(libs.plugins.stockbridge.android.compose)
    alias(libs.plugins.stockbridge.hilt)
}

android {
    namespace = "com.teamterra.stockbridge.core.ui"
}

dependencies {
    api(projects.core.designsystem)
    api(projects.core.data)
    api(libs.androidx.appcompat)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
}
