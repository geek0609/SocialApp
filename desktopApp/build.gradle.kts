import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    jvm {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    sourceSets {
        jvmMain.dependencies {
            implementation(projects.shared)
            implementation(libs.compose.desktop.currentOs)
            implementation(libs.kotlinx.coroutines.swing)
        }
    }
}

compose.desktop {
    application {
        mainClass = "net.nosial.socialapp.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            modules("jdk.unsupported", "java.naming")
            packageName = "SocialApp"
            packageVersion = "1.0.0"
            description = "Socialbox client"
            vendor = "Socialbox"

            linux {
                packageName = "socialapp"
            }
            windows {
                menuGroup = "SocialApp"
                upgradeUuid = "9a34a62d-8f1a-4b4e-9d6a-0c8e78c8f411"
            }
            macOS {
                bundleID = "net.nosial.socialapp"
                infoPlist {
                    extraKeysRawXml = """
                        <key>NSMicrophoneUsageDescription</key>
                        <string>Record voice messages to send in your chats.</string>
                    """.trimIndent()
                }
            }
        }
    }
}
