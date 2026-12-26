pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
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

rootProject.name = "Damda"

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

include(":app")

// Core modules
include(":core:model")
include(":core:currency")
include(":core:analytics")
include(":core:database")
include(":core:datastore")
include(":core:parser")
include(":core:data")
include(":core:notification")
include(":core:ui")

// Feature modules (strictly isolated from each other)
include(":feature:share")
include(":feature:home")
include(":feature:detail")
include(":feature:sync")
include(":feature:report")
include(":feature:settings")
include(":feature:social")
