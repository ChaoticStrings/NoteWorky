plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Optional module: the full-screen alarm screen and the USE_FULL_SCREEN_INTENT
// permission. The app finds it at runtime by intent action, never by class,
// so removing this module needs no code changes. See docs/FULL_SCREEN_ALARM.md.
android {
    namespace = "com.noteworky.alarm"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
}

dependencies {
    implementation(project(":core"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
}
