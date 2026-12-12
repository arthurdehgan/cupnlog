// Top-level build file: AGP 9.x provides built-in Kotlin support for the
// Android app module, so no separate kotlin-android plugin is needed there.
// The shared module uses the Kotlin Multiplatform + Android-KMP library plugins.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.kmp.library) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.compose.compiler) apply false
}
