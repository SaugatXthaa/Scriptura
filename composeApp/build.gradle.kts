import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
    id("com.android.application")
}

/* Guitar-heads artwork (HeadData.kt) is committed with the exact same base64
 * image data the web app used, so no code generation is needed at build time. */


kotlin {
    androidTarget {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    listOf(
        iosX64(),
        iosArm64(),
        iosSimulatorArm64(),
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "ComposeApp"
            isStatic = true
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
        }

        androidMain.dependencies {
            implementation("androidx.activity:activity-compose:1.9.2")
            implementation("androidx.core:core-ktx:1.13.1")
        }
    }
}

android {
    namespace = "com.scriptura.metropulse"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.scriptura.metropulse"
        minSdk = 24
        targetSdk = 35
        // CI passes -PappVersionCode=<run number> so every OTA build outranks the last.
        versionCode = (project.findProperty("appVersionCode") as String?)?.toIntOrNull() ?: 1
        // single source of truth: BuildInfo.VERSION_NAME (read from the source file)
        versionName = Regex("VERSION_NAME = \"([0-9.]+)\"")
            .find(file("src/commonMain/kotlin/com/scriptura/metropulse/update/BuildInfo.kt").readText())
            ?.groupValues?.get(1) ?: "1.2.1"
    }

    signingConfigs {
        create("release") {
            /* Stable self-generated key committed to the repo — required so that
             * OTA-installed updates have the same signature as the installed app
             * (a fresh debug key per CI machine would break updating over the top). */
            storeFile = rootProject.file("metropulse-release.keystore")
            storePassword = "metropulse2026"
            keyAlias = "metropulse"
            keyPassword = "metropulse2026"
            // Explicitly enable every scheme: v1 (JAR) signatures keep older
            // Play Protect / package verifiers happy, v2/v3 are required for
            // modern devices and OTA installs over the same key.
            enableV1Signing = true
            enableV2Signing = true
            enableV3Signing = true
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
