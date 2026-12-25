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

rootProject.name = "copper"

include(":app")

include(":core:model")
include(":core:designsystem")
include(":core:feature")
include(":core:security")
include(":core:database")
include(":core:settings")

// Capture: turning bank SMS (and, from Phase 4, payment-app notifications) into transactions.
include(":capture:sms")
include(":capture:notifications")

// One line per feature. Deleting a feature means deleting its line here,
// its line in app/.../FeatureRegistry.kt, and its folder.
include(":feature:home")
include(":feature:transactions")
include(":feature:settings")
include(":feature:widget")
include(":feature:sorting")
include(":feature:insights")
include(":feature:budgets")
include(":feature:bills")
include(":feature:lending")
include(":feature:search")
include(":feature:backup")
include(":feature:statements")
