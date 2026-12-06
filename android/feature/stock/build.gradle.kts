// Stock (task 23): the shop's shelf most urgent first, one item's batches and what Stockbridge is doing about them,
// the helper's stock count, and the daily expiry alert.
plugins {
    alias(libs.plugins.stockbridge.android.library)
    alias(libs.plugins.stockbridge.android.compose)
    alias(libs.plugins.stockbridge.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.teamterra.stockbridge.feature.stock"
    testOptions.unitTests.isIncludeAndroidResources = true
}

dependencies {
    implementation(projects.core.ui)
    implementation(projects.feature.counter)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    implementation(libs.androidx.hilt.work)
    implementation(libs.androidx.work.runtime.ktx)
    ksp(libs.androidx.hilt.compiler)

    testImplementation(projects.core.testing)
    testImplementation(libs.turbine)
    testImplementation(libs.robolectric)
    testImplementation(libs.ktor.client.mock)
    testImplementation(libs.ktor.client.content.negotiation)
    testImplementation(libs.ktor.serialization.kotlinx.json)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
