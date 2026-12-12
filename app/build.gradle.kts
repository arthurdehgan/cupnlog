plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

// Thin Android entry module: MainActivity, CupnlogApplication, the manifest and
// launcher resources. All UI/domain code lives in :shared (Compose Multiplatform);
// this module only wires the platform entry points to it. AGP 9 built-in Kotlin
// applies here too, so there is deliberately no org.jetbrains.kotlin.android plugin.
android {
    namespace = "app.cupnlog"
    compileSdk = 37

    defaultConfig {
        applicationId = "app.cupnlog"
        minSdk = 26
        targetSdk = 37
        versionCode = 6
        versionName = "0.4.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
}
