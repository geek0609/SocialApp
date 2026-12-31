import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.io.File

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

val desktopOnly = providers.gradleProperty("desktopOnly").orNull?.toBoolean() == true

if (!desktopOnly) {
    pluginManager.apply(libs.plugins.androidKotlinMultiplatformLibrary.get().pluginId)
}

kotlin {
    applyDefaultHierarchyTemplate()

    if (!desktopOnly) {
        extensions.configure<com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget>("androidLibrary") {
            namespace = "org.socialbox.socialapp.shared"
            compileSdk {
                version = release(37) {
                    minorApiLevel = 2
                }
            }
            minSdk = libs.versions.android.minSdk.get().toInt()
            androidResources.enable = true
            compilerOptions {
                jvmTarget.set(JvmTarget.JVM_17)
            }
        }
    }

    jvm {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.ui)
            implementation(libs.compose.components.resources)
            implementation(libs.compose.material.icons.extended)
            implementation(libs.kotlinx.coroutines.core)
        }

        val jvmCommonMain = create("jvmCommonMain") {
            dependsOn(commonMain.get())
            dependencies {
                compileOnly(libs.jna)
            }
        }

        if (!desktopOnly) {
            getByName("androidMain") {
                dependsOn(jvmCommonMain)
                dependencies {
                    implementation("net.java.dev.jna:jna:${libs.versions.jna.get()}@aar")
                    implementation(libs.kotlinx.coroutines.android)
                    implementation(libs.androidx.activity.compose)
                }
            }
        }

        jvmMain {
            dependsOn(jvmCommonMain)
            dependencies {
                implementation(libs.jna)
                implementation(libs.kotlinx.coroutines.swing)
                implementation(libs.compose.desktop.currentOs)
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.kotlinx.coroutines.test)
                implementation("org.jetbrains.compose.ui:ui-test:${libs.versions.compose.multiplatform.get()}")
            }
        }
    }
}

compose.resources {
    publicResClass = true
    packageOfResClass = "org.socialbox.socialapp.resources"
}

tasks.withType<Test>().configureEach {
    val rustPaths = listOf(
        rootProject.file("rust/target/release").absolutePath,
        rootProject.file("rust/target/debug").absolutePath,
    ).joinToString(File.pathSeparator)
    val existing = System.getProperty("jna.library.path")
    systemProperty(
        "jna.library.path",
        if (existing.isNullOrBlank()) rustPaths else "$existing${File.pathSeparator}$rustPaths",
    )
}
