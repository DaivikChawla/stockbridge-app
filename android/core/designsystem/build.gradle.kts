// Stockbridge design system. The files in src/main/kotlin/.../theme are generated from design/tokens.json
// by scripts/gen-tokens.mjs; never edit them by hand. Components and the catalogue live beside them.
plugins {
    alias(libs.plugins.stockbridge.android.library)
    alias(libs.plugins.stockbridge.android.compose)
}

android {
    namespace = "com.teamterra.stockbridge.core.designsystem"
}

dependencies {
    api(platform(libs.androidx.compose.bom))
    api(libs.androidx.compose.material3)
    api(libs.androidx.compose.ui)
    implementation(libs.androidx.core.ktx)
}
