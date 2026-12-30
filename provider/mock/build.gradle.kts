plugins {
    alias(libs.plugins.android.library)
}
dependencies {
    api(project(":core:model"))
}
dependencies { implementation(libs.kotlinx.coroutines.core) }
