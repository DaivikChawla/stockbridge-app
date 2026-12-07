import groovy.json.JsonSlurper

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
        // The local API for the emulator (the host machine). The debug menu can change it, for a laptop on the LAN;
        // `-Pstockbridge.localUrl=http://10.0.2.2:8010` picks another port when 8000 is taken.
        buildConfigField(
            "String",
            "LOCAL_URL",
            "\"${providers.gradleProperty("stockbridge.localUrl").getOrElse("http://10.0.2.2:8000")}\""
        )
        // The deployed API, from `-Pstockbridge.azureUrl=https://...` or gradle.properties. Empty means not set.
        buildConfigField("String", "AZURE_URL", "\"${providers.gradleProperty("stockbridge.azureUrl").getOrElse("")}\"")
        // Push (task 22, ADR-029): Firebase's client config from a git-ignored google-services.json, read here instead
        // of by the google-services plugin. No file (CI, a fresh clone) means empty fields and push off.
        firebaseConfig(
            providers.fileContents(layout.projectDirectory.file("google-services.json")).asText.orNull,
            "com.teamterra.stockbridge.shop"
        )
            .forEach { (name, value) -> buildConfigField("String", name, "\"$value\"") }
    }

    androidResources {
        // English first, Hindi optional (ADR-020). AGP writes locales_config.xml for the per-app language setting.
        generateLocaleConfig = true
        localeFilters += listOf("en", "hi")
    }

    buildFeatures {
        buildConfig = true
    }

    // The demo build shares the debug-only sources and resources (debug menu, cleartext to a local server).
    sourceSets {
        maybeCreate("demo").apply {
            kotlin.srcDir("src/debug/kotlin")
            res.srcDir("src/debug/res")
            manifest.srcFile("src/debug/AndroidManifest.xml")
        }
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

// The generated profile goes to src/main, so release and the stage `demo` build both ship it (task 24c).
baselineProfile {
    mergeIntoMain = true
}

dependencies {
    implementation(projects.core.ui)
    implementation(projects.feature.onboarding)
    implementation(projects.feature.counter)
    implementation(projects.feature.bills)
    implementation(projects.feature.requests)
    implementation(projects.feature.stock)
    implementation(projects.feature.books)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)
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
    testImplementation(projects.core.testing)
}

/**
 * The four Firebase values for [packageName] from a google-services.json text, or empty strings when there is no
 * file. A file that has no client for this package fails the build: a wrong file must not ship silently.
 */
fun firebaseConfig(json: String?, packageName: String): Map<String, String> {
    val empty = mapOf("FIREBASE_APP_ID" to "", "FIREBASE_API_KEY" to "", "FIREBASE_PROJECT_ID" to "", "FIREBASE_SENDER_ID" to "")
    if (json.isNullOrBlank()) return empty
    @Suppress("UNCHECKED_CAST")
    val root = JsonSlurper().parseText(json) as Map<String, Any?>
    val project = root["project_info"] as Map<String, Any?>

    @Suppress("UNCHECKED_CAST")
    val clients = root["client"] as List<Map<String, Any?>>
    val client =
        clients.firstOrNull { c ->
            ((c["client_info"] as Map<*, *>)["android_client_info"] as Map<*, *>)["package_name"] == packageName
        } ?: error("google-services.json has no Android client for $packageName")
    val appId = (client["client_info"] as Map<*, *>)["mobilesdk_app_id"] as String
    val apiKey = ((client["api_key"] as List<*>).first() as Map<*, *>)["current_key"] as String
    return mapOf(
        "FIREBASE_APP_ID" to appId,
        "FIREBASE_API_KEY" to apiKey,
        "FIREBASE_PROJECT_ID" to project["project_id"] as String,
        "FIREBASE_SENDER_ID" to project["project_number"] as String
    )
}
