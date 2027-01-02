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
        jvmTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

val appVersionName = providers.gradleProperty("socialapp.versionName").orElse("0.1.0").get()
val desktopPackageVersion = providers.gradleProperty("socialapp.desktopPackageVersion")
    .orElse(
        appVersionName.takeIf { v ->
            val major = v.substringBefore('.').toIntOrNull() ?: 0
            major >= 1
        } ?: "1.0.0",
    )
    .get()

compose.desktop {
    application {
        mainClass = "net.nosial.socialapp.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            modules("jdk.unsupported", "java.naming")
            packageName = "SocialApp"
            packageVersion = desktopPackageVersion
            description = "Socialbox client"
            vendor = "Socialbox"
            licenseFile.set(rootProject.file("LICENSE"))

            fileAssociation(
                mimeType = "application/x-socialbox-key",
                extension = "sbkey",
                description = "Socialbox Key File",
            )
            fileAssociation(
                mimeType = "application/x-socialbox-mail",
                extension = "sbmail",
                description = "Socialbox Portable Mail",
            )
            fileAssociation(
                mimeType = "application/x-socialbox-chat",
                extension = "sbchat",
                description = "Socialbox Portable Chat",
            )
            fileAssociation(
                mimeType = "application/x-socialbox-post",
                extension = "sbpost",
                description = "Socialbox Portable Post",
            )
            fileAssociation(
                mimeType = "application/x-socialbox-archive",
                extension = "sbxa",
                description = "Socialbox Account Archive",
            )
            fileAssociation(
                mimeType = "application/x-socialbox-backup",
                extension = "sbbackup",
                description = "Socialbox Encrypted Backup",
            )

            linux {
                packageName = "socialapp"
                shortcut = true
                appCategory = "Network"
            }
            windows {
                menuGroup = "SocialApp"
                upgradeUuid = "9a34a62d-8f1a-4b4e-9d6a-0c8e78c8f411"
                shortcut = true
                menu = true
                dirChooser = true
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
