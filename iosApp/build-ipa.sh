#!/bin/bash
# Builds an (unsigned) IPA for iPhone device from the Kotlin/Native static
# framework + the Swift shell, without any .xcodeproj — pure toolchain calls.
#
# Usage: ./iosApp/build-ipa.sh <path-to-ComposeApp.framework> <output.ipa>
#
# The result is ad-hoc signed ("sign -") so it installs via AltStore /
# Sideloadly / Xcode devices; add a real identity in CI to produce a signed
# IPA for TestFlight.
set -euo pipefail

FRAMEWORK_DIR="${1:?usage: build-ipa.sh <framework-dir> <output.ipa>}"
OUT_IPA="${2:?usage: build-ipa.sh <framework-dir> <output.ipa>}"
HERE="$(cd "$(dirname "$0")" && pwd)"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

APP="$WORK/Payload/MetroPulse.app"
mkdir -p "$APP"

echo "▸ compiling Swift entry (arm64, iOS 14+)"
xcrun -sdk iphoneos swiftc \
  -target arm64-apple-ios14.0 \
  -parse-as-library \
  -framework ComposeApp -F "$FRAMEWORK_DIR" \
  "$HERE/Source/MetroPulseApp.swift" \
  -o "$APP/MetroPulse"

echo "▸ bundling"
cp "$HERE/Support/Info.plist" "$APP/Info.plist"
mkdir -p "$APP/Frameworks"

echo "▸ ad-hoc signing"
codesign --force --sign - --timestamp=none "$APP" >/dev/null 2>&1 || codesign --force --sign - "$APP"

echo "▸ packing $OUT_IPA"
mkdir -p "$(dirname "$OUT_IPA")"
(cd "$WORK" && zip -q -r "$OLDPWD/$OUT_IPA" Payload)

echo "✓ $OUT_IPA"
