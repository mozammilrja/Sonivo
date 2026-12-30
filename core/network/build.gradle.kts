plugins { alias(libs.plugins.kotlin.jvm) }
dependencies {
    api(project(":core:model"))
    api(libs.okhttp)
    testImplementation(libs.okhttp.mockwebserver)
}
