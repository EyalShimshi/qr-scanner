import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose)
}

/** Raised every round (BUILD-PLAYBOOK.md §3): development builds are 0.<minor>.<CI run number>. */
val minorVersion = 4

android {
    namespace = "io.github.eyalshimshi.qrscanner"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "io.github.eyalshimshi.qrscanner"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        // CI builds count up, so each new APK installs as an update of the previous one.
        val buildNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionCode = buildNumber
        // Release tags (v1.0.0) name the version; other builds are development builds.
        versionName = System.getenv("APP_VERSION_NAME")?.removePrefix("v")?.takeIf { it.isNotBlank() }
            ?: "0.$minorVersion.$buildNumber"
        ndk {
            // zxing-cpp's and CameraX's native code: 64- and 32-bit ARM phones, and x86-64 for the CI
            // emulator and Chromebooks.
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
    }

    signingConfigs {
        // The release key, when CI provides it from the repository secrets (MAINTAINING.md).
        // Without it, builds are signed with a throwaway debug key and won't update each other.
        val keystore = System.getenv("RELEASE_KEYSTORE_FILE")?.let { file(it) }
        if (keystore != null && keystore.exists()) {
            create("release") {
                storeFile = keystore
                storePassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("RELEASE_KEY_ALIAS") ?: "qrscanner"
                keyPassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        getByName("release") {
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            // R8 shrinks and obfuscates the code and drops unused resources. Each build's mapping
            // file decodes its crash reports; the emulator smoke test proves the shrunk app runs.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    lint {
        checkReleaseBuilds = false
    }

    kotlin {
        compilerOptions {
            jvmTarget = JvmTarget.fromTarget("17")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging.resources {
        excludes += "/META-INF/AL2.0"
        excludes += "/META-INF/LGPL2.1"
    }

    // MapLibre's native library is large: compressed in the APK it's a 18 MB download instead of 45 MB
    // (SPEC.md D-42); Android unpacks it once at install.
    packaging.jniLibs.useLegacyPackaging = true
}

tasks.withType<Test>().configureEach {
    testLogging {
        events("passed", "skipped", "failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

dependencies {
    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    // Reads every barcode format (native, Apache-2.0); creating codes uses ZXing's Java writers.
    implementation(libs.zxing.cpp)
    implementation(libs.zxing.core)
    // The maps (SPEC.md D-42): MapLibre's OpenGL renderer (BSD-2), drawing OpenFreeMap's vector tiles.
    implementation(libs.maplibre.android)
    // MapLibre's HTTP client, to give it one that retries a broken download (SPEC.md D-42).
    implementation(libs.okhttp)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
}
