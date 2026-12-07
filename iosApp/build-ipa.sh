#!/bin/bash
# Builds an IPA for iPhone device from the Kotlin/Native static framework +
# the Swift shell, without any .xcodeproj — pure toolchain calls.
#
# Usage:
#   ./iosApp/build-ipa.sh <framework-dir> <output.ipa>
#       → unsigned IPA (ad-hoc "sign -"): sideload with AltStore / Sideloadly
#         / Xcode, or re-sign later with sign-ipa.sh.
#
#   ./iosApp/build-ipa.sh <framework-dir> <output.ipa> \
#         --sign "<distribution identity>" --profile <path.mobileprovision>
#       → FULLY SIGNED IPA: embeds the provisioning profile, applies its
#         entitlements and signs with the given Apple distribution identity.
#         Installs directly on the devices listed in the profile (ad-hoc /
#         enterprise distribution) and is TestFlight-shaped.
set -euo pipefail

FRAMEWORK_DIR="${1:?usage: build-ipa.sh <framework-dir> <output.ipa> [--sign identity --profile profile]}"
OUT_IPA="${2:?usage: build-ipa.sh <framework-dir> <output.ipa>}"
shift 2

SIGN_IDENTITY=""
PROFILE=""
BUNDLE_ID=""

while [ $# -gt 0 ]; do
  case "$1" in
    --sign)    SIGN_IDENTITY="${2:?--sign needs an identity}"; shift 2 ;;
    --profile) PROFILE="${2:?--profile needs a .mobileprovision}"; shift 2 ;;
    --bundle-id) BUNDLE_ID="${2:?--bundle-id needs a value}"; shift 2 ;;
    *) echo "unknown option: $1" >&2; exit 2 ;;
  esac
done

HERE="$(cd "$(dirname "$0")" && pwd)"
INVOCATION_DIR="$PWD"   # deterministic replacement for fragile $OLDPWD
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

APP="$WORK/Payload/MetroPulse.app"
mkdir -p "$APP"

echo "▸ compiling Swift entry (arm64, iOS 14+)"
# every Swift source in Source/ (MetroPulseApp.swift + CrashBox.swift black box)
xcrun -sdk iphoneos swiftc \
  -target arm64-apple-ios14.0 \
  -parse-as-library \
  -framework ComposeApp -F "$FRAMEWORK_DIR" \
  "$HERE"/Source/*.swift \
  -o "$APP/MetroPulse"

echo "▸ bundling"
cp "$HERE/Support/Info.plist" "$APP/Info.plist"
# profiles with a SPECIFIC application-identifier (non-wildcard, e.g. an
# in-house MDM profile for one exact app id) require the app bundle id to
# match — override it at packaging time, BEFORE the sanity check below
if [ -n "$BUNDLE_ID" ]; then
  plutil -replace CFBundleIdentifier -string "$BUNDLE_ID" "$APP/Info.plist"
  echo "  bundle id -> $BUNDLE_ID"
fi
mkdir -p "$APP/Frameworks"
# home-screen icons (declared in Info.plist CFBundleIcons) — without them the
# app installs with a blank white tile (TrollStore/sideload installers)
if [ -d "$HERE/Icons" ]; then
  cp "$HERE/Icons/"*.png "$APP/"
fi

if [ -n "$SIGN_IDENTITY" ]; then
  echo "▸ signing (identity: $SIGN_IDENTITY)"

  if [ -z "$PROFILE" ] || [ ! -f "$PROFILE" ]; then
    echo "!! --sign was given but the provisioning profile is missing" >&2
    exit 1
  fi

  # 1. sanity: the profile must match the app's bundle id
  security cms -D -i "$PROFILE" > "$WORK/profile.plist"
  APP_ID_ENT=$(plutil -extract 'Entitlements.application-identifier' raw -o - "$WORK/profile.plist" 2>/dev/null || echo "")
  BUNDLE_ID=$(plutil -extract CFBundleIdentifier raw -o - "$APP/Info.plist")
  if [ -n "$APP_ID_ENT" ] && [[ "$APP_ID_ENT" != *"$BUNDLE_ID" ]]; then
    echo "!! provisioning profile is for '$APP_ID_ENT' but the app is '$BUNDLE_ID'" >&2
    echo "   create the profile for bundle id com.scriptura.metropulse" >&2
    exit 1
  fi

  # 2. embed the profile + extract its entitlements for codesign
  cp "$PROFILE" "$APP/embedded.mobileprovision"
  plutil -extract Entitlements xml1 -o "$WORK/entitlements.plist" "$WORK/profile.plist"

  # 3. sign nested code first (defensive — static framework has none), then the app
  find "$APP/Frameworks" -name "*.framework" -print0 2>/dev/null | while IFS= read -r -d '' fw; do
    codesign --force --sign "$SIGN_IDENTITY" --timestamp=none "$fw"
  done
  codesign --force --sign "$SIGN_IDENTITY" \
    --entitlements "$WORK/entitlements.plist" \
    --timestamp=none --generate-entitlement-der \
    "$APP"

  echo "▸ verifying signature"
  codesign --verify --strict --verbose=1 "$APP"
  codesign -dvv "$APP" 2>&1 | sed 's/^/    /'
else
  echo "▸ ad-hoc signing (unsigned IPA — sideload via AltStore/Sideloadly/Xcode)"
  codesign --force --sign - --timestamp=none "$APP" >/dev/null 2>&1 || codesign --force --sign - "$APP"
  # structural integrity gate: a broken ad-hoc signature would make every
  # re-signing tool start from a corrupt CodeDirectory
  codesign --verify --strict --verbose=1 "$APP"
  echo "  ad-hoc signature verified OK"
fi

echo "▸ packing $OUT_IPA"
mkdir -p "$(dirname "$INVOCATION_DIR/$OUT_IPA")"
(cd "$WORK" && zip -q -r "$INVOCATION_DIR/$OUT_IPA" Payload)

echo "✓ $OUT_IPA"
