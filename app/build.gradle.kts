import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// Release signing never lives in git: environment variables SONIVO_KEYSTORE_FILE, SONIVO_KEYSTORE_PASSWORD, SONIVO_KEY_ALIAS and
// SONIVO_KEY_PASSWORD, or an untracked keystore.properties with storeFile, storePassword, keyAlias and keyPassword.
val signing = Properties().apply {
    rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
    mapOf("storeFile" to "SONIVO_KEYSTORE_FILE", "storePassword" to "SONIVO_KEYSTORE_PASSWORD", "keyAlias" to "SONIVO_KEY_ALIAS", "keyPassword" to "SONIVO_KEY_PASSWORD")
        .forEach { (key, env) -> System.getenv(env)?.let { setProperty(key, it) } }
}

/** Provider settings come from ~/.gradle/gradle.properties, -P or the environment, never from the repository (docs/API_INTEGRATION.md). */
fun setting(name: String, default: String = "") = providers.gradleProperty(name).orElse(providers.environmentVariable(name)).getOrElse(default)

/** Sources that may be part of a release, see app/approved-sources.properties. */
val approvedSources = Properties().apply { file("approved-sources.properties").inputStream().use(::load) }.filterValues { it == "yes" }.keys.map { it.toString() }.sorted()

android {
    namespace = "com.sonivo.audio"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        applicationId = "com.sonivo.audio"
        minSdk = 26
        targetSdk = 37
        versionCode = 4
        versionName = "1.3.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "OSHOWORLD_FEED_URL", "\"${setting("SONIVO_OSHOWORLD_FEED_URL")}\"")
        buildConfigField("String", "OSHOWORLD_MEDIA_URL", "\"${setting("SONIVO_OSHOWORLD_MEDIA_URL", "https://oshoworld.com/")}\"")
        buildConfigField("String", "APPROVED_SOURCES", "\"*\"")
        // What a release would contain; shown on the diagnostics page of every build.
        buildConfigField("String", "RELEASE_SOURCES", "\"${approvedSources.joinToString(",")}\"")
        buildConfigField("String", "JAMENDO_CLIENT_ID", "\"${setting("SONIVO_JAMENDO_CLIENT_ID")}\"")
        buildConfigField("String", "AUDIUS_API_KEY", "\"${setting("SONIVO_AUDIUS_API_KEY")}\"")
        buildConfigField("String", "OSHOWORLD_TOKEN", "\"${setting("SONIVO_OSHOWORLD_TOKEN")}\"")
        buildConfigField("String", "YOUTUBE_API_KEY", "\"${setting("SONIVO_YOUTUBE_API_KEY")}\"")
        buildConfigField("boolean", "OSHOWORLD_DOWNLOADS", setting("SONIVO_OSHOWORLD_DOWNLOADS_PERMITTED", "false"))
    }
    signingConfigs {
        if (signing.getProperty("storeFile") != null) create("release") {
            storeFile = rootProject.file(signing.getProperty("storeFile"))
            storePassword = signing.getProperty("storePassword")
            keyAlias = signing.getProperty("keyAlias")
            keyPassword = signing.getProperty("keyPassword")
        }
    }
    buildTypes {
        debug { applicationIdSuffix = ".debug"; versionNameSuffix = "-debug" }
        release {
            isMinifyEnabled = true
            buildConfigField("String", "APPROVED_SOURCES", "\"${approvedSources.joinToString(",")}\"")
            // Private addresses, tokens and ids of sources that aren't approved must not end up in the APK.
            if ("jamendo" !in approvedSources) buildConfigField("String", "JAMENDO_CLIENT_ID", "\"\"")
            if ("audius" !in approvedSources) buildConfigField("String", "AUDIUS_API_KEY", "\"\"")
            if ("youtube" !in approvedSources) buildConfigField("String", "YOUTUBE_API_KEY", "\"\"")
            if ("oshoworld" !in approvedSources) { buildConfigField("String", "OSHOWORLD_FEED_URL", "\"\""); buildConfigField("String", "OSHOWORLD_TOKEN", "\"\""); buildConfigField("String", "OSHOWORLD_MEDIA_URL", "\"https://oshoworld.com/\""); buildConfigField("boolean", "OSHOWORLD_DOWNLOADS", "false") }
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
        // Production behaviour with the staging feed; signed with the debug key so it can be installed for testing.
        create("staging") {
            initWith(getByName("release"))
            buildConfigField("String", "APPROVED_SOURCES", "\"*\"")
            buildConfigField("String", "JAMENDO_CLIENT_ID", "\"${setting("SONIVO_JAMENDO_CLIENT_ID")}\"")
            buildConfigField("String", "AUDIUS_API_KEY", "\"${setting("SONIVO_AUDIUS_API_KEY")}\"")
            buildConfigField("String", "OSHOWORLD_FEED_URL", "\"${setting("SONIVO_OSHOWORLD_FEED_URL")}\"")
            buildConfigField("String", "OSHOWORLD_MEDIA_URL", "\"${setting("SONIVO_OSHOWORLD_MEDIA_URL", "https://oshoworld.com/")}\"")
            buildConfigField("String", "OSHOWORLD_TOKEN", "\"${setting("SONIVO_OSHOWORLD_TOKEN")}\"")
            buildConfigField("String", "YOUTUBE_API_KEY", "\"${setting("SONIVO_YOUTUBE_API_KEY")}\"")
            applicationIdSuffix = ".staging"
            versionNameSuffix = "-staging"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    buildFeatures { compose = true; buildConfig = true }
    testOptions { unitTests.isIncludeAndroidResources = true }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    lint { checkDependencies = true; textReport = true; textOutput = file("build/reports/lint.txt"); abortOnError = true }
}

/** A production build must only ever talk HTTPS. */
val checkReleaseEndpoints by tasks.registering {
    val urls = listOf("SONIVO_OSHOWORLD_FEED_URL" to setting("SONIVO_OSHOWORLD_FEED_URL"), "SONIVO_OSHOWORLD_MEDIA_URL" to setting("SONIVO_OSHOWORLD_MEDIA_URL", "https://oshoworld.com/"))
    doLast { urls.forEach { (name, url) -> check(url.isEmpty() || url.startsWith("https://")) { "$name must start with https:// in a release build" } } }
}
tasks.matching { it.name == "preReleaseBuild" }.configureEach { dependsOn(checkReleaseEndpoints) }

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:ui"))
    implementation(project(":data"))
    implementation(project(":provider:oshoworld"))
    implementation(project(":provider:online"))
    implementation(project(":provider:youtube"))
    debugImplementation(project(":provider:mock"))
    implementation(project(":service:playback"))
    implementation(project(":service:widget"))
    listOf("browse", "player", "library", "settings", "video").forEach { implementation(project(":feature:$it")) }
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.hilt.work)
    implementation(libs.androidx.work.runtime)
    implementation(libs.coil.network)
    implementation(libs.coil.compose)
    implementation(libs.okhttp)
    constraints { implementation(libs.guava) { because("CVE-2026-102554 in the version Media3 asks for") } }
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.uiautomator)
    androidTestImplementation(libs.okhttp.mockwebserver)
}
