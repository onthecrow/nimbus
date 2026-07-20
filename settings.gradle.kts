rootProject.name = "Nimbus"

// TYPESAFE_PROJECT_ACCESSORS is deliberately off: it names the root accessor after
// rootProject.name, which would collide with the :nimbus module — both generate getNimbus().
// Plain project(":name") notation costs nothing and lets the project and the library share a name.

// Publishing credentials live in nimbus/gradle.properties, which is gitignored. Gradle reads a
// subproject's own gradle.properties natively, so nothing has to be wired up here — and the root
// gradle.properties stays free of secrets, which matters because that one IS committed.

pluginManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        // Locally published artifacts (:nimbus via publishToMavenLocal). Listed first, so a local
        // build of a version shadows the one released to Maven Central.
        mavenLocal()
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
    }
}

include(":androidApp")
include(":desktopApp")
include(":shared")
include(":nimbus")
include(":baselineprofile")
