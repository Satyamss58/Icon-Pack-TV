#!/usr/bin/env bash
# Zero-network single-APK builder using Android SDK command-line tools
# (aapt2 + javac + d8 + zipalign + apksigner).
# Builds the unified Slate TV Icons v3.0.0 APK (Banners + Icons + ContentProvider).

set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SDK="${ANDROID_HOME:-/opt/android-sdk}"
BUILD_TOOLS="$SDK/build-tools/35.0.0"
PLATFORM_JAR="$SDK/platforms/android-35/android.jar"

AAPT2="$BUILD_TOOLS/aapt2"
D8="$BUILD_TOOLS/d8"
ZIPALIGN="$BUILD_TOOLS/zipalign"
APKSIGNER="$BUILD_TOOLS/apksigner"

DIST_DIR="$ROOT/dist"
KEYSTORE="$HOME/.android/debug.keystore"
KEY_ALIAS="androiddebugkey"
KS_PASS="android"
KEY_PASS="android"
mkdir -p "$DIST_DIR" "$(dirname "$KEYSTORE")"

if [ -n "${SIGNING_KEYSTORE_BASE64:-}" ]; then
  KEYSTORE="$ROOT/build/release.jks"
  mkdir -p "$(dirname "$KEYSTORE")"
  printf '%s' "$SIGNING_KEYSTORE_BASE64" | base64 -d > "$KEYSTORE"
  KEY_ALIAS="${SIGNING_KEY_ALIAS:-slatetv}"
  KS_PASS="${SIGNING_KEYSTORE_PASS:?SIGNING_KEYSTORE_PASS required when SIGNING_KEYSTORE_BASE64 is set}"
  KEY_PASS="${SIGNING_KEY_PASS:-$KS_PASS}"
  echo "Using persistent signing keystore (alias=$KEY_ALIAS)"
elif [ ! -f "$KEYSTORE" ]; then
  keytool -genkeypair -v \
    -keystore "$KEYSTORE" \
    -storepass "$KS_PASS" \
    -alias "$KEY_ALIAS" \
    -keypass "$KEY_PASS" \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Android Debug,O=Android,C=US" >/dev/null 2>&1
fi

PKG="dev.slatetv.iconpack"
WORK="$ROOT/build/sdk-unified"
OUT_APK="$DIST_DIR/slate-tv-icons-debug.apk"

echo "=== Building unified Slate TV Icons v3.3.1 ($PKG) ==="
rm -rf "$WORK"
mkdir -p "$WORK/gen/dev/slatetv/iconpack" "$WORK/classes" "$WORK/compiled" "$WORK/dex"

cat > "$WORK/gen/dev/slatetv/iconpack/BuildConfig.java" <<EOF
package dev.slatetv.iconpack;
public final class BuildConfig {
    public static final boolean DEBUG = true;
    public static final String APPLICATION_ID = "$PKG";
    public static final String VERSION_NAME = "3.3.1";
    public static final int VERSION_CODE = 8;
}
EOF

"$AAPT2" compile --dir "$ROOT/app/src/main/res" -o "$WORK/compiled/main.zip"

sed "s|<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\">|<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\" package=\"$PKG\" android:versionCode=\"8\" android:versionName=\"3.3.1\">|" \
  "$ROOT/app/src/main/AndroidManifest.xml" > "$WORK/AndroidManifest.xml"

"$AAPT2" link \
  -I "$PLATFORM_JAR" \
  --manifest "$WORK/AndroidManifest.xml" \
  --java "$WORK/gen" \
  --custom-package dev.slatetv.iconpack \
  --min-sdk-version 23 \
  --target-sdk-version 35 \
  --auto-add-overlay \
  -A "$ROOT/app/src/main/assets" \
  -o "$WORK/unsigned.apk" \
  "$WORK/compiled/main.zip"

javac --release 17 \
  -cp "$PLATFORM_JAR" \
  -d "$WORK/classes" \
  $(find "$ROOT/app/src/main/java" -name '*.java') \
  "$WORK/gen/dev/slatetv/iconpack/BuildConfig.java" \
  "$WORK/gen/dev/slatetv/iconpack/R.java"

"$D8" \
  --min-api 23 \
  --lib "$PLATFORM_JAR" \
  --output "$WORK/dex" \
  $(find "$WORK/classes" -name '*.class')

(cd "$WORK/dex" && zip -q "$WORK/unsigned.apk" classes.dex)

"$ZIPALIGN" -f -p 4 "$WORK/unsigned.apk" "$WORK/aligned.apk"
"$APKSIGNER" sign \
  --ks "$KEYSTORE" \
  --ks-key-alias "$KEY_ALIAS" \
  --ks-pass "pass:$KS_PASS" \
  --key-pass "pass:$KEY_PASS" \
  --out "$OUT_APK" \
  "$WORK/aligned.apk"

"$APKSIGNER" verify "$OUT_APK"
SIZE="$(du -h "$OUT_APK" | cut -f1)"
echo "OK: $OUT_APK ($SIZE)"
