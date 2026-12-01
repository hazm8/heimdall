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

rootProject.name = "heimdall"

// Every module listed here must have an entry in ARCHITECTURE.md (enforced by `checkArchitecture`).
include(":app")
include(":core")
include(":link")
