// AGP 9.0-9.5 bring KGP 2.2.10 at runtime; this puts the catalog's newer KGP on the classpath instead
// (AGP 9 release notes, "Upgrade to a higher KGP or KSP version").
buildscript {
    dependencies {
        classpath(libs.kotlin.gradle.plugin)
        classpath(libs.ksp.gradle.plugin)
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.android.test) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.room) apply false
    alias(libs.plugins.baselineprofile) apply false
    alias(libs.plugins.spotless)
}

// ktlint through Spotless. Generated files are left out: their generators are the source of truth.
spotless {
    kotlin {
        target("**/src/**/*.kt")
        targetExclude(
            "**/build/**",
            "**/core/designsystem/src/main/kotlin/com/teamterra/stockbridge/core/designsystem/theme/**",
            "**/core/model/src/main/kotlin/com/teamterra/stockbridge/core/model/api/**",
        )
        ktlint(libs.versions.ktlint.get())
    }
    kotlinGradle {
        target("*.gradle.kts", "**/*.gradle.kts")
        targetExclude("**/build/**")
        ktlint(libs.versions.ktlint.get())
    }
}
