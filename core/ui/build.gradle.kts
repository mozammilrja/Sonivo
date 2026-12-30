plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}
dependencies {
    api(project(":core:model"))
    implementation(libs.coil.compose)
    implementation(libs.kotlinx.serialization.json)
}
