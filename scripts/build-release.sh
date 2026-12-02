#!/usr/bin/env bash
# Builds, signs, verifies and packages a release APK.
# Requires INTOUCH_KEYSTORE_PATH, INTOUCH_KEYSTORE_PASSWORD, INTOUCH_KEY_ALIAS,
# INTOUCH_KEY_PASSWORD and ANDROID_HOME (or ANDROID_SDK_ROOT).
set -euo pipefail
cd "$(dirname "$0")/.."

VERSION="$(sed -n 's/^versionName=//p' version.properties)"
VERSION_CODE="$(sed -n 's/^versionCode=//p' version.properties)"
[ -n "$VERSION" ] && [ -n "$VERSION_CODE" ] || { echo "version.properties is incomplete" >&2; exit 1; }

: "${INTOUCH_KEYSTORE_PATH:?set INTOUCH_KEYSTORE_PATH}"
: "${INTOUCH_KEYSTORE_PASSWORD:?set INTOUCH_KEYSTORE_PASSWORD}"
: "${INTOUCH_KEY_ALIAS:?set INTOUCH_KEY_ALIAS}"
: "${INTOUCH_KEY_PASSWORD:?set INTOUCH_KEY_PASSWORD}"
export ANDROID_HOME="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
[ -n "$ANDROID_HOME" ] || { echo "ANDROID_HOME or ANDROID_SDK_ROOT must be set" >&2; exit 1; }

GRADLE="${GRADLE_BIN:-}"
if [ -z "$GRADLE" ]; then
  if [ -x ./gradlew ]; then GRADLE="./gradlew"; else GRADLE="gradle"; fi
fi

echo "== no-relay gate"
./scripts/check-no-relay.sh

echo "== core tests"
$GRADLE --no-daemon --console=plain :core:test

echo "== transport tests"
$GRADLE --no-daemon --console=plain :app:testDebugUnitTest

echo "== release build ($VERSION / $VERSION_CODE)"
$GRADLE --no-daemon --console=plain :app:assembleRelease

mkdir -p dist
APK="app/build/outputs/apk/release/app-release.apk"
OUT="dist/InTouch-${VERSION}.apk"
cp "$APK" "$OUT"

APKSIGNER="$(find "$ANDROID_HOME/build-tools" -type f -name apksigner | sort -V | tail -1)"
[ -n "$APKSIGNER" ] || { echo "apksigner not found under $ANDROID_HOME/build-tools" >&2; exit 1; }
"$APKSIGNER" verify --verbose --print-certs "$OUT" | tee "dist/signature.txt"

CERT_HEX="$("$APKSIGNER" verify --print-certs "$OUT" | sed -n 's/.*certificate SHA-256 digest: //p' | head -1)"
[ -n "$CERT_HEX" ] || { echo "could not read the signing certificate" >&2; exit 1; }
printf '%s' "$CERT_HEX" | tr 'a-f' 'A-F' | sed 's/../&:/g; s/:$//' > dist/cert-sha256.txt

# aapt2 ships as an x86-64 binary; on other hosts the build points at an emulated copy.
GRADLE_PROPS="${GRADLE_USER_HOME:-$HOME/.gradle}/gradle.properties"
AAPT2="$(sed -n 's/^android\.aapt2FromMavenOverride=//p' "$GRADLE_PROPS" 2>/dev/null | tail -1)"
[ -n "$AAPT2" ] || AAPT2="$(find "$ANDROID_HOME/build-tools" -type f -name aapt2 | sort -V | tail -1)"
if [ -n "$AAPT2" ] && "$AAPT2" version >/dev/null 2>&1; then
  "$AAPT2" dump badging "$OUT" 2>/dev/null | head -6 || true
else
  echo "aapt2 could not run on this host; skipping badging dump"
fi

(cd dist && sha256sum "InTouch-${VERSION}.apk" > SHA256SUMS)
cat "dist/SHA256SUMS"

echo
echo "Signed APK: $OUT"
echo "Certificate: $(cat dist/cert-sha256.txt 2>/dev/null || echo unknown)"
