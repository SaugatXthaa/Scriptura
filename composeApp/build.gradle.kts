import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.concurrent.TimeUnit

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
    id("com.android.application")
}

/* Regenerate HeadData.kt (guitar-heads artwork, exact web app image data)
 * before compiling. Node.js is available on CI runners and most dev boxes;
 * without it the committed placeholder compiles and the heads fall back to
 * the drawn headstock. */
val hasNode = try {
    val p = ProcessBuilder("node", "--version").start()
    p.waitFor(10, TimeUnit.SECONDS) && p.exitValue() == 0
} catch (_: Exception) {
    false
}
if (hasNode) {
    val generateHeadAssets = tasks.register<Exec>("generateHeadAssets") {
        workingDir(rootDir)
        commandLine("node", "tools/generate-head-assets.mjs")
    }
    tasks.configureEach {
        if (name == "preBuild" || name.startsWith("compileKotlin") || name.startsWith("link")) {
            dependsOn(generateHeadAssets)
        }
    }
}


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
        versionCode = 1
        versionName = "1.0.0"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
