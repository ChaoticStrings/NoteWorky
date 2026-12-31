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
    // Versions live here so a plugin is only downloaded when a module applies it.
    // That lets `./gradlew -PcoreOnly :core:test` run without the Android SDK.
    plugins {
        id("com.android.application") version "9.5.3"
        id("com.android.library") version "9.5.3"
        id("org.jetbrains.kotlin.jvm") version "2.4.21"
        id("org.jetbrains.kotlin.plugin.compose") version "2.4.21"
        id("com.google.devtools.ksp") version "2.3.16"
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
    }
}

rootProject.name = "NoteWorky"

include(":core")
if (!providers.gradleProperty("coreOnly").isPresent) {
    include(":app")
    // The full-screen alarm lives in its own module so it can be removed if
    // Google Play rejects USE_FULL_SCREEN_INTENT. See docs/FULL_SCREEN_ALARM.md.
    include(":fullscreen-alarm")
}
