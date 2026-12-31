plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

val androidAbi = "arm64-v8a"
val minAndroidApi = libs.versions.android.minSdk.get().toInt()
val nativeDir = layout.buildDirectory.dir("generated/socialapp/jniLibs").get().asFile
val buildAndroidCore = tasks.register<Exec>("buildAndroidCore") {
    workingDir(rootProject.file("rust"))
    inputs.files(rootProject.file("rust/Cargo.toml"), rootProject.file("rust/Cargo.lock"))
    inputs.dir(rootProject.file("rust/src"))
    inputs.property("abi", androidAbi)
    inputs.property("api", minAndroidApi)
    outputs.file(nativeDir.resolve("$androidAbi/libsocialapp_core.so"))
    environment("RUSTFLAGS", "${System.getenv("RUSTFLAGS").orEmpty()} -C link-arg=-Wl,-z,max-page-size=16384".trim())
    commandLine(
        "cargo", "ndk", "-t", androidAbi, "--platform", minAndroidApi.toString(),
        "-o", nativeDir.absolutePath, "build", "--lib", "--release", "--locked",
    )
}

val releaseKeystore = System.getenv("SOCIALAPP_KEYSTORE").orEmpty()

android {
    namespace = "net.nosial.socialapp"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "net.nosial.socialapp"
        minSdk = minAndroidApi
        ndk.abiFilters += androidAbi
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    sourceSets.getByName("main").jniLibs.directories.apply {
        clear()
        add(nativeDir.absolutePath)
    }

    if (releaseKeystore.isNotEmpty()) {
        signingConfigs.create("release") {
            storeFile = rootProject.file(releaseKeystore)
            storePassword = System.getenv("SOCIALAPP_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("SOCIALAPP_KEY_ALIAS")?.ifEmpty { null } ?: "socialapp"
            keyPassword = storePassword
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            // Without the release key the APK can be tried out, but it cannot update a released one
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

tasks.named("preBuild") {
    dependsOn(buildAndroidCore)
}

dependencies {
    implementation(projects.shared)
    implementation(libs.androidx.activity.compose)
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation(libs.kotlinx.coroutines.test)
}
