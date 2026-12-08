#!/bin/bash
# Builds the FRAMEWORK-FREE single-binary IPA from the Kotlin/Native
# linkReleaseExecutableIos* output (the pure-Kotlin UIApplicationMain entry in
# KotlinMain.kt). No Swift compiler, no Xcode, and critically NO embedded
# framework: the .app contains exactly ONE Mach-O binary + Info.plist + icons
# + the offline map assets.
#
# Why this variant exists: on-device re-signing tools (ESign/SideStore class)
# corrupt the replacement of an existing signature blob on LARGE EMBEDDED
# FRAMEWORKS — the v1.9.x diagnostic reports show launch validation passing,
# the UI appearing, then a silent SIGKILL when a corrupted framework code page
# first executes. A single-binary .app removes the embedded-framework
# replacement path entirely; it is the shape every such tool handles.
#
# Usage:
#   ./iosApp/build-kt-ipa.sh <executable> <output.ipa> [--adhoc]
#       default  → VIRGIN IPA: every pre-existing signature (the linker's
#                  ad-hoc LC_CODE_SIGNATURE) is stripped, so re-signing tools
#                  start from zero.
#       --adhoc  → keep/sign an ad-hoc signature (simulator installs).
set -euo pipefail

EXE_IN="${1:?usage: build-kt-ipa.sh <executable> <output.ipa> [--adhoc]}"
OUT_IPA="${2:?usage: build-kt-ipa.sh <executable> <output.ipa> [--adhoc]}"
shift 2

ADHOC=0
while [ $# -gt 0 ]; do
  case "$1" in
    --adhoc) ADHOC=1 ;;
    *) echo "unknown option: $1" >&2; exit 2 ;;
  esac
  shift
done

HERE="$(cd "$(dirname "$0")" && pwd)"
INVOCATION_DIR="$PWD"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

APP="$WORK/Payload/MetroPulse.app"
mkdir -p "$APP"

echo "▸ single-binary bundling (framework-free kt variant)"
cp "$EXE_IN" "$APP/MetroPulse"
chmod +x "$APP/MetroPulse"
cp "$HERE/Support/Info.plist" "$APP/Info.plist"
# stamp the bundle version from BuildInfo.kt (single source of truth)
APP_VERSION=$(grep -oE 'VERSION_NAME = "[0-9.]+"' \
  "$HERE/../composeApp/src/commonMain/kotlin/com/scriptura/metropulse/update/BuildInfo.kt" \
  | cut -d '"' -f2 || true)
if [ -n "$APP_VERSION" ]; then
  plutil -replace CFBundleShortVersionString -string "$APP_VERSION" "$APP/Info.plist"
  echo "  version -> $APP_VERSION"
fi

# home-screen icons (declared in Info.plist CFBundleIcons)
if [ -d "$HERE/Icons" ]; then
  cp "$HERE/Icons/"*.png "$APP/"
fi

# MetroPulse Maps offline web assets + bundled demo region + glyph PBFs —
# all located at runtime via NSBundle.mainBundle, identical layout to the
# standard IPA (see build-ipa.sh).
MAP_ASSETS="$HERE/../composeApp/map-assets"
if [ -d "$MAP_ASSETS/web" ]; then
  cp -R "$MAP_ASSETS/web" "$APP/Web"
  echo "  packed Web/ map assets: $(du -sh "$APP/Web" | cut -f1)"
fi
if [ -d "$MAP_ASSETS/data" ]; then
  mkdir -p "$APP/Data"
  cp -R "$MAP_ASSETS/data" "$APP/Data/"
  echo "  packed Data/ demo region: $(du -sh "$APP/Data" | cut -f1)"
fi
if [ -d "$MAP_ASSETS/glyphs" ]; then
  cp -R "$MAP_ASSETS/glyphs" "$APP/Glyphs"
  echo "  packed Glyphs/ map label fonts: $(du -sh "$APP/Glyphs" | cut -f1)"
fi

if [ "$ADHOC" = "1" ]; then
  echo "▸ ad-hoc signing (simulator/sideload fallback)"
  codesign --force --sign - --timestamp=none "$APP" >/dev/null 2>&1 || codesign --force --sign - "$APP"
  codesign --verify --strict --verbose=1 "$APP"
  echo "  ad-hoc signature verified OK"
else
  echo "▸ virgin mode — stripping the linker's pre-existing ad-hoc signature"
  codesign --remove-signature "$APP/MetroPulse" 2>/dev/null || true
  rm -rf "$APP/_CodeSignature"
  if otool -l "$APP/MetroPulse" | grep -q LC_CODE_SIGNATURE; then
    echo "!! main binary still carries LC_CODE_SIGNATURE — virgin strip failed" >&2
    exit 1
  fi
  echo "  single binary carries zero code signatures"
fi

# ── Structure gate: prove the framework-free shape ──────────────────────────
if [ -d "$APP/Frameworks" ]; then
  echo "!! Frameworks/ dir present — this must be a SINGLE-binary .app" >&2
  exit 1
fi
if otool -l "$APP/MetroPulse" | grep -q 'ComposeApp.framework'; then
  echo "!! binary still links ComposeApp.framework — wrong binary?" >&2
  exit 1
fi
ARCH=$(lipo -info "$APP/MetroPulse" 2>/dev/null | awk -F': ' '{print $NF}')
echo "  binary architecture: $ARCH"
SIZE=$(stat -f%z "$APP/MetroPulse")
echo "  single binary: $SIZE bytes (all Kotlin/Compose/Skia linked in)"
if [ "$SIZE" -lt 1000000 ]; then
  echo "!! binary suspiciously small (< 1 MB) — the Kotlin entry did not link?" >&2
  exit 1
fi
if ! plutil -extract CFBundleExecutable raw -o - "$APP/Info.plist" 2>/dev/null | grep -q MetroPulse; then
  echo "!! Info.plist CFBundleExecutable mismatch" >&2
  exit 1
fi
echo "  framework-free shape OK"

echo "▸ packing $OUT_IPA"
mkdir -p "$(dirname "$INVOCATION_DIR/$OUT_IPA")"
(cd "$WORK" && zip -q -r "$INVOCATION_DIR/$OUT_IPA" Payload)

echo "✓ $OUT_IPA"
