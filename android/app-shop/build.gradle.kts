plugins {
    alias(libs.plugins.stockbridge.android.application)
    alias(libs.plugins.stockbridge.android.compose)
    alias(libs.plugins.stockbridge.hilt)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.baselineprofile)
}

android {
    namespace = "com.teamterra.stockbridge.shop"

    defaultConfig {
        applicationId = "com.teamterra.stockbridge.shop"
        versionCode = 1
        versionName = "0.1.0"
    }

    androidResources {
        // English first, Hindi optional (ADR-020). AGP writes locales_config.xml for the per-app language setting.
        generateLocaleConfig = true
        localeFilters += listOf("en", "hi")
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // The build for the stage demo: R8 like release (smooth at 120 Hz), signed with the debug key so it installs,
        // and with the debug menu (environment, Simulated demo mode). Libraries fall back to their release variant.
        create("demo") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
        }
    }
}

dependencies {
    implementation(projects.core.designsystem)
    implementation(projects.core.data)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    implementation(libs.androidx.hilt.work)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.profileinstaller)
    debugImplementation(projects.feature.debug)
    "demoImplementation"(projects.feature.debug)
    baselineProfile(projects.baselineprofile)

    testImplementation(libs.junit)
}
