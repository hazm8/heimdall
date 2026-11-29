// Throwaway hardware probe for "Verify the Thor's displays and controller on real hardware".
// Lives on a probe/ branch only; never merged. Build: ./gradlew -p probe :app:installDebug
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
    versionCatalogs {
        create("libs") { from(files("../gradle/libs.versions.toml")) }
    }
}

rootProject.name = "thor-probe"
include(":app")
