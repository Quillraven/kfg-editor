pluginManagement {
    includeBuild("build-logic")
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    @Suppress("UnstableApiUsage")
    repositories {
        mavenCentral()
        // Google hosts the AndroidX libraries of Compose
        google {
            content { includeGroupAndSubgroups("androidx") }
        }
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

include(":kfg-editor")
include(":demo")

rootProject.name = "kfg-editor"
