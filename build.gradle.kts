import com.android.build.api.dsl.LibraryExtension
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.room) apply false
}

/** Shared conventions, so each module only declares what is specific to it. */
subprojects {
    val modulePath = path
    pluginManager.withPlugin("org.jetbrains.kotlin.jvm") {
        extensions.configure<JavaPluginExtension> {
            sourceCompatibility = JavaVersion.VERSION_17
            targetCompatibility = JavaVersion.VERSION_17
        }
        extensions.configure<KotlinJvmProjectExtension> { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }
        dependencies {
            "testImplementation"(libs.junit)
            "testImplementation"(libs.kotlinx.coroutines.test)
        }
        // `./gradlew testDebugUnitTest` covers the pure Kotlin modules too.
        tasks.register("testDebugUnitTest") { dependsOn("test") }
    }
    pluginManager.withPlugin("com.android.library") {
        extensions.configure<LibraryExtension> {
            namespace = "com.sonivo" + modulePath.replace(':', '.')
            compileSdk { version = release(37) { minorApiLevel = 2 } }
            defaultConfig {
                minSdk = 26
                testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
            }
            compileOptions {
                sourceCompatibility = JavaVersion.VERSION_17
                targetCompatibility = JavaVersion.VERSION_17
            }
            testOptions {
                unitTests.isIncludeAndroidResources = true
                unitTests.all { it.maxHeapSize = "768m"; it.failOnNoDiscoveredTests = false }
            }
        }
        dependencies {
            "testImplementation"(libs.junit)
            "testImplementation"(libs.kotlinx.coroutines.test)
            "testImplementation"(libs.robolectric)
            "testImplementation"(libs.androidx.test.core)
            "testImplementation"(libs.androidx.test.ext.junit)
        }
    }
    pluginManager.withPlugin("org.jetbrains.kotlin.plugin.compose") {
        dependencies {
            "implementation"(platform(libs.compose.bom))
            "implementation"(libs.compose.ui)
            "implementation"(libs.compose.foundation)
            "implementation"(libs.compose.material3)
        }
    }
    pluginManager.withPlugin("com.google.dagger.hilt.android") {
        dependencies {
            "implementation"(libs.hilt.android)
            "ksp"(libs.hilt.compiler)
        }
    }
    if (modulePath.startsWith(":feature:")) {
        pluginManager.withPlugin("com.android.library") {
            dependencies {
                "implementation"(project(":core:model"))
                "implementation"(project(":core:ui"))
                "implementation"(project(":data"))
                "implementation"(libs.androidx.lifecycle.runtime.compose)
                "implementation"(libs.androidx.lifecycle.viewmodel.compose)
                "implementation"(libs.androidx.hilt.navigation.compose)
                "implementation"(libs.kotlinx.coroutines.android)
                "testImplementation"(platform(libs.compose.bom))
                "testImplementation"(libs.compose.ui.test.junit4)
                "debugImplementation"(libs.compose.ui.test.manifest)
            }
        }
    }
}

/**
 * Dagger's annotation processor can deadlock while its classes initialise in several modules at the same instant (Hilt 2.61, KSP 2.3.16:
 * XTypeName and XClassName wait for each other). One at a time is safe, and only a little slower.
 */
abstract class KspLock : BuildService<BuildServiceParameters.None>
val kspLock = gradle.sharedServices.registerIfAbsent("kspLock", KspLock::class) { maxParallelUsages.set(1) }
subprojects { tasks.matching { it.name.startsWith("ksp") }.configureEach { usesService(kspLock) } }
