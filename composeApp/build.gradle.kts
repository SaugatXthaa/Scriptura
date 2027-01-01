import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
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
            // DYNAMIC framework (default) — the main app binary stays a tiny Swift
            // shell (~1 MB) and all Kotlin/Compose code lives in the embedded
            // Frameworks/ComposeApp.framework, the standard shape every iOS signing
            // tool handles (same layout as Flutter's App.framework / RN pods).
            // The previous isStatic=true produced a 36 MB monolithic executable —
            // a shape free-cert re-signing tools corrupt (silent SIGKILL at first
            // page-in of a bad code page, seconds after the UI appears).
            isStatic = false
        }
        // Framework-free single-binary IPA variant (MetroPulse-<version>-kt.ipa):
        // links the whole app (Kotlin + Compose + Skia) into ONE Mach-O executable
        // driven by the pure-Kotlin UIApplicationMain entry in KotlinMain.kt —
        // no Swift compiler, no Xcode, and crucially NO embedded framework for
        // on-device re-signing tools to corrupt (the v1.9.x diagnostic reports
        // show the kill happens when a corrupted framework code page first
        // executes; a single-binary .app removes that failure path entirely).
        iosTarget.binaries.executable {
            entryPoint = "com.scriptura.metropulse.main"
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
            // chord library (com.chordlib): decodes the bundled chords_*.json
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
            // Create Songs: kotlinx.datetime.Clock (the standalone project's
            // kotlin.time.Clock needs Kotlin 2.1+; this app builds on 2.0.21)
            implementation("org.jetbrains.kotlinx:kotlinx-datetime:0.6.1")
            // In-app OTA: hot-swappable chord/audio/theme bundles (HTTP + JSON)
            implementation("io.ktor:ktor-client-core:3.0.1")
            implementation("io.ktor:ktor-client-content-negotiation:3.0.1")
            implementation("io.ktor:ktor-serialization-kotlinx-json:3.0.1")
        }

        androidMain.dependencies {
            implementation("androidx.activity:activity-compose:1.9.2")
            implementation("androidx.core:core-ktx:1.13.1")
            implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
            // In-app OTA: OkHttp HTTP engine + zero-config Context init
            implementation("io.ktor:ktor-client-okhttp:3.0.1")
            implementation("androidx.startup:startup-runtime:1.2.0")
            // Create Songs (Tools): PDF glyph-positions import (pdfbox) and
            // the bundled on-device ML Kit text recogniser (offline OCR of
            // imported pictures / PDF pages) — both run fully on-device
            implementation("com.tom-roush:pdfbox-android:2.0.27.0")
            implementation("com.google.mlkit:text-recognition:16.0.1")
            // The Devanagari model reads Nepali lyrics on imported sheets (Latin is bundled above)
            implementation("com.google.mlkit:text-recognition-devanagari:16.0.1")
        }

        iosMain.dependencies {
            // In-app OTA: Darwin (NSURLSession) HTTP engine
            implementation("io.ktor:ktor-client-darwin:3.0.1")
        }

        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

// Desktop-JVM unit tests (commonTest on the android target): android.jar's
// org.json is a THROWING STUB outside a device, so Json.android.kt's
// parseJson would fail every codec/parser test. The real org.json on the
// test runtime classpath restores device-identical parsing — app code is
// untouched and release builds never see this dependency.
dependencies {
    testImplementation("org.json:json:20240303")
}

android {
    namespace = "com.scriptura.metropulse"
    compileSdk = 35


    defaultConfig {
        applicationId = "com.scriptura.metropulse"
        minSdk = 24
        targetSdk = 35
        // Single source of truth: BuildInfo.VERSION_NAME (read from the source file).
        val vName = Regex("VERSION_NAME = \"([0-9.]+)\"")
            .find(file("src/commonMain/kotlin/com/scriptura/metropulse/update/BuildInfo.kt").readText())
            ?.groupValues?.get(1) ?: "1.2.1"
        versionName = vName
        // OTA UPDATE FIX (user: "update is installing to app in device but
        // not updating the app"): the versionCode used to be the CI RUN
        // NUMBER — a device whose installed build came from a later run than
        // the release being offered (e.g. a dev-build sideloaded the day
        // before) had a HIGHER versionCode than the release APK, and Android
        // silently refused the "update": the installer ran, "App installed"
        // flashed, and the app stayed on the old version. Now the versionCode
        // is derived FROM THE VERSION ITSELF — major*1,000,000 + minor*1,000
        // + patch (1.61.0 → 1_061_000) — so it is strictly monotonic with the
        // version name: every version bump outranks every older install no
        // matter which CI run produced it, and no run-number regression can
        // ever block an update again.
        val v = vName.split(".").map { it.toIntOrNull() ?: 0 }
        versionCode = (project.findProperty("appVersionCode") as String?)?.toIntOrNull()
            ?: (v.getOrElse(0) { 0 } * 1_000_000 + v.getOrElse(1) { 0 } * 1_000 + v.getOrElse(2) { 0 })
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
