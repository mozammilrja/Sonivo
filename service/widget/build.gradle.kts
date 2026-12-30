plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}
dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:ui"))
    implementation(project(":data"))
    implementation(project(":service:playback"))
    implementation(libs.glance.appwidget)
    implementation(libs.kotlinx.coroutines.android)
}
