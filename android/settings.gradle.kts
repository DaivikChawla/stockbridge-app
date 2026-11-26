pluginManagement {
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

rootProject.name = "stockbridge"

// Modules from AGENTS.md section 3. Feature modules (feature/<name>) are added by the prompts that build them.
include(":app-shop")
include(":app-delivery")
include(":core:designsystem")
include(":core:model")
include(":core:network")
include(":core:data")
include(":core:testing")
