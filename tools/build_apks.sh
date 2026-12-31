#!/usr/bin/env bash
# Zero-network 2-APK builder using Android SDK command-line tools
# (aapt2 + javac + d8 + zipalign + apksigner).
#
# Usage:
#   bash tools/build_apks.sh                # builds both Manager + Icon Pack APKs
#   bash tools/build_apks.sh --manager-only # builds dist/slate-tv-manager-debug.apk
#   bash tools/build_apks.sh --pack-only    # builds dist/slate-tv-pack-debug.apk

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

BUILD_MANAGER=1
BUILD_PACK=1
for arg in "$@"; do
  case "$arg" in
    --manager-only) BUILD_PACK=0 ;;
    --pack-only) BUILD_MANAGER=0 ;;
    *) echo "Unknown flag: $arg" >&2; exit 2 ;;
  esac
done

read_gradle_prop() {
  local file="$1" key="$2"
  grep -E "^[[:space:]]*${key}[[:space:]]+" "$file" | head -n1 | awk '{print $2}' | tr -d "'\" "
}

build_module() {
  local mod_dir="$1"
  local pkg="$2"
  local out_name="$3"
  local label="$4"

  local ver_code ver_name
  ver_code="$(read_gradle_prop "$mod_dir/build.gradle" versionCode)"
  ver_name="$(read_gradle_prop "$mod_dir/build.gradle" versionName)"
  local pkg_path="${pkg//.//}"
  local work="$ROOT/build/sdk-${out_name}"
  local out_apk="$DIST_DIR/${out_name}.apk"

  echo "=== Building $label v${ver_name} (code ${ver_code}, $pkg) ==="
  rm -rf "$work"
  mkdir -p "$work/gen/$pkg_path" "$work/classes" "$work/compiled" "$work/dex"

  cat > "$work/gen/$pkg_path/BuildConfig.java" <<EOF
package $pkg;
public final class BuildConfig {
    public static final boolean DEBUG = true;
    public static final String APPLICATION_ID = "$pkg";
    public static final String VERSION_NAME = "$ver_name";
    public static final int VERSION_CODE = $ver_code;
}
EOF

  "$AAPT2" compile --dir "$mod_dir/src/main/res" -o "$work/compiled/main.zip"

  sed "s|<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\">|<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\" package=\"$pkg\" android:versionCode=\"$ver_code\" android:versionName=\"$ver_name\">|" \
    "$mod_dir/src/main/AndroidManifest.xml" > "$work/AndroidManifest.xml"

  local -a asset_args=()
  if [ -d "$mod_dir/src/main/assets" ]; then
    asset_args=(-A "$mod_dir/src/main/assets")
  fi

  "$AAPT2" link \
    -I "$PLATFORM_JAR" \
    --manifest "$work/AndroidManifest.xml" \
    --java "$work/gen" \
    --custom-package "$pkg" \
    --min-sdk-version 23 \
    --target-sdk-version 35 \
    --auto-add-overlay \
    "${asset_args[@]}" \
    -o "$work/unsigned.apk" \
    "$work/compiled/main.zip"

  javac --release 17 \
    -cp "$PLATFORM_JAR" \
    -d "$work/classes" \
    $(find "$mod_dir/src/main/java" -name '*.java') \
    "$work/gen/$pkg_path/BuildConfig.java" \
    "$work/gen/$pkg_path/R.java"

  "$D8" \
    --min-api 23 \
    --lib "$PLATFORM_JAR" \
    --output "$work/dex" \
    $(find "$work/classes" -name '*.class')

  (cd "$work/dex" && zip -q "$work/unsigned.apk" classes.dex)

  "$ZIPALIGN" -f -p 4 "$work/unsigned.apk" "$work/aligned.apk"
  "$APKSIGNER" sign \
    --ks "$KEYSTORE" \
    --ks-key-alias "$KEY_ALIAS" \
    --ks-pass "pass:$KS_PASS" \
    --key-pass "pass:$KEY_PASS" \
    --out "$out_apk" \
    "$work/aligned.apk"

  "$APKSIGNER" verify "$out_apk"
  local size
  size="$(du -h "$out_apk" | cut -f1)"
  echo "OK: $out_apk ($size)"
}

rm -f "$DIST_DIR"/*.apk
if [ "$BUILD_MANAGER" -eq 1 ]; then
  build_module "$ROOT/app" "dev.slatetv.iconpack" "slate-tv-manager-debug" "Slate TV Icons Manager"
fi
if [ "$BUILD_PACK" -eq 1 ]; then
  build_module "$ROOT/pack" "dev.slatetv.iconpack.pack" "slate-tv-pack-debug" "Slate TV Icons Pack"
fi
