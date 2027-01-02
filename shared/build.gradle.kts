import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.io.File

abstract class RustlsPlatformVerifierVersion :
    ValueSource<String, RustlsPlatformVerifierVersion.Params> {
    interface Params : ValueSourceParameters {
        val lockFile: RegularFileProperty
    }

    override fun obtain(): String {
        val lockFile = parameters.lockFile.get().asFile
        val lines = lockFile.readLines()
        val idx = lines.indexOfFirst { it.trim() == "name = \"rustls-platform-verifier-android\"" }
        val version = if (idx < 0) {
            null
        } else {
            lines.drop(idx + 1)
                .firstOrNull { it.trimStart().startsWith("version = ") }
                ?.substringAfter('"', "")
                ?.substringBefore('"', "")
                ?.takeIf { it.isNotEmpty() }
        }
        return version ?: error("rustls-platform-verifier-android not found in ${lockFile.path}")
    }
}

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
    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    if (!desktopOnly) {
        extensions.configure<com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget>("androidLibrary") {
            namespace = "net.nosial.socialapp.shared"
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
            val rustlsVerifierVersion = providers.of(RustlsPlatformVerifierVersion::class.java) {
                parameters.lockFile.set(rootProject.layout.projectDirectory.file("rust/Cargo.lock"))
            }
            getByName("androidMain") {
                dependsOn(jvmCommonMain)
                dependencies {
                    implementation("net.java.dev.jna:jna:${libs.versions.jna.get()}@aar")
                    implementation("org.rustls:rustls-platform-verifier:${rustlsVerifierVersion.get()}")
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
    packageOfResClass = "net.nosial.socialapp.resources"
}

tasks.withType<Test>().configureEach {
    val requireLive = providers.gradleProperty("requireLiveTests").orNull == "true"
    val mocks = providers.environmentVariable("SOCIALBOX_E2E_DNS_MOCKS").orNull.orEmpty()
    val reportDns = providers.environmentVariable("SOCIALBOX_REPORT_TEST_DNS").orNull.orEmpty()
    val reportKey = providers.environmentVariable("SOCIALBOX_REPORT_TEST_KEY_FILE").orNull.orEmpty()
    if (requireLive) {
        filter {
            includeTestsMatching("net.nosial.socialapp.LiveBridgeE2eTest")
            isFailOnNoMatchingTests = true
        }
        doFirst {
            check(mocks.isNotBlank() && File(mocks).let { it.isFile && it.canRead() && it.length() > 0 }) {
                "Set SOCIALBOX_E2E_DNS_MOCKS to a readable, nonempty isolated test fixture."
            }
            check(
                listOf(reportDns, reportKey).all { path ->
                    path.isNotBlank() && File(path).let { it.isFile && it.canRead() && it.length() > 0 }
                },
            ) {
                "Set SOCIALBOX_REPORT_TEST_DNS and SOCIALBOX_REPORT_TEST_KEY_FILE for the isolated reports fixture."
            }
        }
    }
    if (requireLive || mocks.isNotBlank() || reportDns.isNotBlank() || reportKey.isNotBlank()) {
        // The fixture servers, native library and account state can change between runs.
        outputs.upToDateWhen { false }
        outputs.doNotCacheIf("Live Socialbox tests") { true }
    }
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
