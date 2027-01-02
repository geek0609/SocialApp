plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

val supportedAbis = setOf("arm64-v8a", "armeabi-v7a", "x86_64")
val androidAbis = providers.gradleProperty("androidAbis")
    .orElse("arm64-v8a")
    .get()
    .split(",")
    .map { it.trim() }
    .filter { it.isNotEmpty() }
    .also { list ->
        require(list.isNotEmpty()) { "androidAbis must specify at least one ABI." }
        val unknown = list.filterNot { it in supportedAbis }
        require(unknown.isEmpty()) { "Unsupported Android ABI(s): $unknown (supported: $supportedAbis)" }
    }
val enableAbiSplits = providers.gradleProperty("androidAbiSplits")
    .map { it.toBoolean() }
    .orElse(false)
    .get()
val appVersionName = providers.gradleProperty("socialapp.versionName").orElse("0.1.0").get()
val appVersionCode = providers.gradleProperty("socialapp.versionCode").orElse("1").get().toInt()
val minAndroidApi = libs.versions.android.minSdk.get().toInt()
val nativeDir = layout.buildDirectory.dir("generated/socialapp/jniLibs").get().asFile

val buildAndroidCore = tasks.register<Exec>("buildAndroidCore") {
    workingDir(rootProject.file("rust"))
    inputs.files(rootProject.file("rust/Cargo.toml"), rootProject.file("rust/Cargo.lock"))
    inputs.dir(rootProject.file("rust/src"))
    inputs.property("abis", androidAbis.joinToString(","))
    inputs.property("api", minAndroidApi)
    outputs.files(androidAbis.map { abi -> nativeDir.resolve("$abi/libsocialapp_core.so") })
    environment("RUSTFLAGS", "${System.getenv("RUSTFLAGS").orEmpty()} -C link-arg=-Wl,-z,max-page-size=16384".trim())
    val abiArgs = androidAbis.flatMap { listOf("-t", it) }
    commandLine(
        listOf("cargo", "ndk") + abiArgs + listOf(
            "--platform", minAndroidApi.toString(),
            "-o", nativeDir.absolutePath,
            "build", "--lib", "--release", "--locked",
        ),
    )
}

android {
    namespace = "net.nosial.socialapp"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    defaultConfig {
        applicationId = "net.nosial.socialapp"
        minSdk = minAndroidApi
        if (!enableAbiSplits) {
            ndk.abiFilters.addAll(androidAbis)
        }
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = appVersionCode
        versionName = appVersionName
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    if (enableAbiSplits) {
        splits {
            abi {
                isEnable = true
                reset()
                include(*androidAbis.toTypedArray())
                isUniversalApk = false
            }
        }
    }

    sourceSets.getByName("main").jniLibs.directories.apply {
        clear()
        add(nativeDir.absolutePath)
    }

    buildTypes {
        debug { applicationIdSuffix = ".debug" }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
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
