#!/usr/bin/env bash
# Zero-network APK builder using installed Android SDK command-line tools
# (aapt2 + javac + d8 + zipalign + apksigner).
# Builds both the `banners` (16:9) and `square` (1:1) flavors cleanly.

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
mkdir -p "$DIST_DIR" "$(dirname "$KEYSTORE")"

if [ ! -f "$KEYSTORE" ]; then
  keytool -genkeypair -v \
    -keystore "$KEYSTORE" \
    -storepass android \
    -alias androiddebugkey \
    -keypass android \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Android Debug,O=Android,C=US" >/dev/null 2>&1
fi

build_flavor() {
  local FLAVOR="$1"
  local PKG="$2"
  local APP_NAME="$3"
  local VARIANT_LABEL="$4"
  local IS_BANNER="$5"
  local OUT_APK="$DIST_DIR/slate-tv-icons-${FLAVOR}-debug.apk"

  echo "=== Building flavor: $FLAVOR ($PKG) ==="
  local WORK="$ROOT/build/sdk-$FLAVOR"
  rm -rf "$WORK"
  mkdir -p "$WORK/gen/dev/slatetv/iconpack" "$WORK/classes" "$WORK/compiled" "$WORK/dex" "$WORK/res-overlay/values"

  # Inject flavor string values
  cat > "$WORK/res-overlay/values/flavor_strings.xml" <<EOF
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="app_name">$APP_NAME</string>
    <string name="pack_variant">$VARIANT_LABEL</string>
</resources>
EOF

  # Generate BuildConfig matching Gradle flavor
  cat > "$WORK/gen/dev/slatetv/iconpack/BuildConfig.java" <<EOF
package dev.slatetv.iconpack;
public final class BuildConfig {
    public static final boolean DEBUG = true;
    public static final String APPLICATION_ID = "$PKG";
    public static final String VERSION_NAME = "1.0.0";
    public static final int VERSION_CODE = 1;
    public static final boolean IS_BANNER_VARIANT = $IS_BANNER;
}
EOF

  # Compile resources (main + flavor + overlay)
  "$AAPT2" compile --dir "$ROOT/app/src/main/res" -o "$WORK/compiled/main.zip"
  "$AAPT2" compile --dir "$ROOT/app/src/$FLAVOR/res" -o "$WORK/compiled/flavor.zip"
  "$AAPT2" compile --dir "$WORK/res-overlay" -o "$WORK/compiled/overlay.zip"

  # Rewrite package attribute in manifest for aapt2 link
  sed "s|<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\">|<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\" package=\"$PKG\" android:versionCode=\"1\" android:versionName=\"1.0.0\">|" \
    "$ROOT/app/src/main/AndroidManifest.xml" > "$WORK/AndroidManifest.xml"

  # Link resources, assets, manifest, and generate R.java (in dev.slatetv.iconpack)
  "$AAPT2" link \
    -I "$PLATFORM_JAR" \
    --manifest "$WORK/AndroidManifest.xml" \
    --java "$WORK/gen" \
    --custom-package dev.slatetv.iconpack \
    --min-sdk-version 23 \
    --target-sdk-version 35 \
    --auto-add-overlay \
    -A "$ROOT/app/src/$FLAVOR/assets" \
    -o "$WORK/unsigned.apk" \
    "$WORK/compiled/main.zip" \
    "$WORK/compiled/flavor.zip" \
    "$WORK/compiled/overlay.zip"

  # Compile Java sources targeting Java 17 (compatible with d8)
  javac --release 17 \
    -cp "$PLATFORM_JAR" \
    -d "$WORK/classes" \
    "$ROOT/app/src/main/java/dev/slatetv/iconpack/MainActivity.java" \
    "$WORK/gen/dev/slatetv/iconpack/BuildConfig.java" \
    "$WORK/gen/dev/slatetv/iconpack/R.java"

  # Dex classes
  "$D8" \
    --min-api 23 \
    --lib "$PLATFORM_JAR" \
    --output "$WORK/dex" \
    $(find "$WORK/classes" -name '*.class')

  # Add classes.dex to APK
  (cd "$WORK/dex" && zip -q "$WORK/unsigned.apk" classes.dex)

  # Align and sign
  "$ZIPALIGN" -f -p 4 "$WORK/unsigned.apk" "$WORK/aligned.apk"
  "$APKSIGNER" sign \
    --ks "$KEYSTORE" \
    --ks-key-alias androiddebugkey \
    --ks-pass pass:android \
    --key-pass pass:android \
    --out "$OUT_APK" \
    "$WORK/aligned.apk"

  "$APKSIGNER" verify "$OUT_APK"
  local SIZE
  SIZE="$(du -h "$OUT_APK" | cut -f1)"
  echo "OK: $OUT_APK ($SIZE)"
}

build_flavor "banners" "dev.slatetv.iconpack" "Slate TV Icons" "16:9 Banners" "true"
build_flavor "square" "dev.slatetv.iconpack.square" "Slate TV Icons (Square)" "1:1 Square Icons" "false"
