pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

rootProject.name = "stockbridge"

// Modules from AGENTS.md section 3. Feature modules (feature/<name>) are added by the prompts that build them.
include(":app-shop")
include(":app-delivery")
include(":core:designsystem")
include(":core:model")
include(":core:network")
include(":core:data")
include(":core:testing")
include(":core:ui")
// Debug builds only: the debug menu (environment, demo mode, event log).
include(":feature:debug")
include(":feature:onboarding")
include(":feature:counter")
include(":feature:bills")
include(":feature:requests")
include(":feature:route")
include(":feature:stock")
include(":feature:books")
// Baseline profile generator for the shop app. Needs a device; not run in CI.
include(":baselineprofile")
