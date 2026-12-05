// API models generated from backend/openapi.json (scripts/gen-api-clients.sh). Never edit them by hand.
plugins {
    alias(libs.plugins.stockbridge.android.library)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.teamterra.stockbridge.core.model"
}

dependencies {
    api(libs.kotlinx.serialization.json)
}
