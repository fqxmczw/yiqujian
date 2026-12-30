#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$ROOT"

VERSION_NAME="$(sed -n 's/.*versionName = "\([^"]*\)".*/\1/p' app/build.gradle.kts | head -n 1)"
VERSION_CODE="$(sed -n 's/.*versionCode = \([0-9]*\).*/\1/p' app/build.gradle.kts | head -n 1)"
VERSION_NAME="${VERSION_NAME:-2.0.0}"
VERSION_CODE="${VERSION_CODE:-37}"

OUTPUT="$ROOT/dist"
mkdir -p "$OUTPUT"

KEYSTORE_PATH="${ANDROID_KEYSTORE_PATH:-}"
SIGNING_MODE="release"
EPHEMERAL_KS=""

if [[ -z "$KEYSTORE_PATH" || ! -f "$KEYSTORE_PATH" ]]; then
  SIGNING_MODE="ephemeral"
  mkdir -p "$ROOT/app/build"
  EPHEMERAL_KS="$ROOT/app/build/ci-ephemeral.keystore"
  KEYSTORE_PATH="$EPHEMERAL_KS"
  export ANDROID_KEYSTORE_PATH="$KEYSTORE_PATH"
  export ANDROID_KEYSTORE_PASSWORD="ephemeral-build-pass"
  export ANDROID_KEY_PASSWORD="ephemeral-build-pass"
  export ANDROID_KEY_ALIAS="yiqujian-ci"
  rm -f "$EPHEMERAL_KS"
  echo "No release keystore found; generating an ephemeral signing keystore for CI/local build."
  keytool -genkeypair -noprompt \
    -keystore "$EPHEMERAL_KS" \
    -storetype PKCS12 \
    -storepass "$ANDROID_KEYSTORE_PASSWORD" \
    -keypass "$ANDROID_KEY_PASSWORD" \
    -alias "$ANDROID_KEY_ALIAS" \
    -keyalg RSA \
    -keysize 2048 \
    -validity 10000 \
    -dname "CN=Yiqujian CI, OU=Build, O=Yiqujian, L=Local, ST=Local, C=CN"
fi

echo "Building 易取件 v${VERSION_NAME} (versionCode=${VERSION_CODE}, signing=${SIGNING_MODE})..."
./gradlew :app:testDebugUnitTest :app:assembleRelease --no-daemon

BUILT_APK="$ROOT/app/build/outputs/apk/release/app-release.apk"
if [[ ! -f "$BUILT_APK" ]]; then
  echo "Expected release APK not found: $BUILT_APK" >&2
  exit 1
fi

APK_VERSIONED="$OUTPUT/yiqujian-v${VERSION_NAME}.apk"
APK_COMPAT="$OUTPUT/express-pickup.apk"
cp "$BUILT_APK" "$APK_VERSIONED"
cp "$BUILT_APK" "$APK_COMPAT"

if [[ -n "$EPHEMERAL_KS" ]]; then
  rm -f "$EPHEMERAL_KS"
fi

(cd "$OUTPUT" && sha256sum "$(basename "$APK_VERSIONED")" > "$(basename "$APK_VERSIONED").sha256")
APK_SHA256="$(awk '{print $1}' "${APK_VERSIONED}.sha256")"
APK_SIZE="$(wc -c < "$APK_VERSIONED" | tr -d ' ')"

echo "APK created: $APK_VERSIONED (${APK_SIZE} bytes, sha256=${APK_SHA256}, signing=${SIGNING_MODE})"

if [[ -n "${GITHUB_OUTPUT:-}" ]]; then
  {
    echo "version_name=${VERSION_NAME}"
    echo "version_code=${VERSION_CODE}"
    echo "apk_filename=$(basename "$APK_VERSIONED")"
    echo "apk_path=${APK_VERSIONED}"
    echo "sha256_path=${APK_VERSIONED}.sha256"
    echo "apk_sha256=${APK_SHA256}"
    echo "apk_size=${APK_SIZE}"
    echo "signing_mode=${SIGNING_MODE}"
  } >> "$GITHUB_OUTPUT"
fi
