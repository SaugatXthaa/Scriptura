# MetroPulse — Scriptura music tools

A native **Kotlin Multiplatform (KMP) + Compose Multiplatform (CMP)** music-tools app:

* **Metronome (MetroPulse)** — BPM dial with tap tempo, time signatures, 5 click
  sounds with pitch/EQ "Modify Sound", themes, accent-first-beat.
* **Guitar tuner** — live pitch detection (autocorrelation) against
  instrument/tuning targets: 6/7/12-string guitar, 4/5-string bass, ukulele;
  standard + dropped/alternate tunings, Manual/Auto string lock, reference tone.
* **Guitar heads** — the exact same guitar-headstock artwork and side string
  names as the original web app (image data carried verbatim), inline and
  full-page, no box outline.

Native on **Android** and **iOS** from one shared codebase. The UI renders with
Compose frames, so it runs at the display's native refresh rate — up to
**144 Hz** — while the metronome audio stays sample-accurate on its own
timeline (independent of frame rate).

This repo previously hosted a base44/Vite web app; all web remnants are being
removed — it is now a pure KMP/CMP project.

## Project layout

```
composeApp/                 shared KMP module
  src/commonMain/kotlin     UI (Metronome, Tuner, Heads), audio contract,
                            pitch detector, models, settings, artwork data
  src/androidMain           AudioTrack metronome, AudioRecord mic, 144 Hz activity
  src/iosMain               AVAudioEngine metronome, input-tap mic
iosApp/                     Swift shell (MetroPulseApp.swift) + unsigned-IPA script
.github/workflows/build.yml CI: APK + IPA on every push; dev-build prerelease
```

## Building

Requirements: JDK 17, Android SDK (platform 35), and Gradle 8.10.2
(`gradle wrapper --gradle-version 8.10.2` creates `./gradlew` if you prefer
the wrapper).

```bash
# Android APK (debug)
gradle :composeApp:assembleDebug          # → composeApp/build/outputs/apk/debug/

# iOS framework + unsigned IPA (macOS + Xcode required)
gradle :composeApp:linkReleaseFrameworkIosArm64
./iosApp/build-ipa.sh composeApp/build/bin/iosArm64/releaseFramework MetroPulse.ipa
```

Open the root folder in **Android Studio** (or **Xcode** for the iOS shell) to
run on a device/emulator. The Android app requests the display's highest
supported refresh mode at startup (60/90/120/144 Hz), and the tuner asks for
microphone permission on first launch.

## CI / releases

Every push to `main` triggers `.github/workflows/build.yml`:

1. builds **debug + release APK** (ubuntu) and an **unsigned IPA** (macos),
2. uploads both as workflow artifacts,
3. refreshes the rolling **`dev-build` prerelease** on the Releases page with
   the fresh APK + IPA — the APK there is a real, installable preview.

Tagging (e.g. `v1.0.0`) publishes a proper GitHub Release with both binaries.

## Artwork provenance

`HeadData.kt` carries the exact base64 image data the original web app used
(`gibsonTunerImages.js`, `headstockImages.js`) — Gibson base + per-string
highlight overlays for guitar/bass, plus per-instrument headstocks — so the
headstock images and side string names are unchanged from the original app.
