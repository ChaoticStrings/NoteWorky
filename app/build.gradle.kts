plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.noteworky.app"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.noteworky.app"
        minSdk = 26 // Android 8.0
        targetSdk = 36
        versionCode = 3
        versionName = "2.0.0"
    }

    // One debug key for every machine (laptop, CI, cloud). Android refuses to update an app
    // signed with a different key, and the only way round that is uninstalling, which wipes
    // every note. This key is for debug builds only; it is public on purpose.
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures { compose = true }

    testOptions { unitTests.isIncludeAndroidResources = true }

    // MigrationTestHelper reads the exported schema JSON files as test assets.
    // Robolectric reads assets from the merged debug variant, so the schemas go there (a few KB, debug builds only).
    sourceSets.getByName("debug").assets.srcDir("$projectDir/schemas")
}

ksp {
    // Keep every schema version in git. Future sync and Google login will need
    // real migrations, and these files are what migration tests compare against.
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.generateKotlin", "true")
}

dependencies {
    implementation(project(":core"))
    // Optional: delete this line (and the include in settings.gradle.kts) to
    // ship without full-screen alarms. Nothing else needs to change.
    implementation(project(":fullscreen-alarm"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons.extended)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.kotlinx.coroutines.android)
    // OpenStreetMap view for the Where picker. No API key, pure Java (no native libraries),
    // so the APK grows by about 1 MB, not the 10+ MB a vector map SDK adds.
    implementation(libs.osmdroid)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.room.testing)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}
