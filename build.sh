#!/usr/bin/env bash
#
# Build Aurora Screensaver into a signed APK.
#
# Works in two environments:
#   1. Termux (local): uses aapt from $PATH, r8.jar + apksig.jar in ./tools.
#   2. GitHub Actions / desktop: uses aapt2, d8, zipalign and apksigner from
#      the Android SDK (set ANDROID_HOME / ANDROID_SDK_ROOT).
#
# Optional environment variables:
#   SDK_JAR       path to android.jar
#   BUILD_TOOLS   path to an Android build-tools directory
#   KEYSTORE      path to the signing keystore (default: tools/aurora.keystore)
#   KS_PASS       keystore password        (default: aurora123)
#   KEY_ALIAS     key alias                (default: aurora)
#   KEY_PASS      key password             (default: same as KS_PASS)
#
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
TOOLS="$ROOT/tools"
BUILD="$ROOT/build"
OUT="$ROOT/AuroraScreensaver.apk"

KEYSTORE="${KEYSTORE:-$TOOLS/aurora.keystore}"
KS_PASS="${KS_PASS:-aurora123}"
KEY_ALIAS="${KEY_ALIAS:-aurora}"
KEY_PASS="${KEY_PASS:-$KS_PASS}"

# ---------------------------------------------------------------- android.jar
SDK_ROOT="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
SDK_JAR="${SDK_JAR:-}"

if [ -z "$SDK_JAR" ] && [ -f "$TOOLS/android.jar" ]; then
    SDK_JAR="$TOOLS/android.jar"
fi
if [ -z "$SDK_JAR" ] && [ -n "$SDK_ROOT" ] && [ -f "$SDK_ROOT/platforms/android-33/android.jar" ]; then
    SDK_JAR="$SDK_ROOT/platforms/android-33/android.jar"
fi
if [ -z "$SDK_JAR" ] && [ -n "$SDK_ROOT" ] && [ -d "$SDK_ROOT/platforms" ]; then
    SDK_JAR="$(ls "$SDK_ROOT"/platforms/android-*/android.jar 2>/dev/null | sort -V | tail -n 1 || true)"
fi
if [ -z "$SDK_JAR" ] || [ ! -f "$SDK_JAR" ]; then
    echo "error: android.jar not found. Run tools/fetch-tools.sh or set SDK_JAR." >&2
    exit 1
fi

# --------------------------------------------------------------- build tools
BUILD_TOOLS="${BUILD_TOOLS:-}"
if [ -z "$BUILD_TOOLS" ] && [ -n "$SDK_ROOT" ] && [ -d "$SDK_ROOT/build-tools" ]; then
    BUILD_TOOLS="$(ls -d "$SDK_ROOT"/build-tools/* 2>/dev/null | sort -V | tail -n 1 || true)"
fi

AAPT2=""
AAPT=""
if [ -n "$BUILD_TOOLS" ] && [ -x "$BUILD_TOOLS/aapt2" ]; then
    AAPT2="$BUILD_TOOLS/aapt2"
elif [ -n "$BUILD_TOOLS" ] && [ -x "$BUILD_TOOLS/aapt" ]; then
    AAPT="$BUILD_TOOLS/aapt"
elif command -v aapt >/dev/null 2>&1; then
    AAPT="$(command -v aapt)"
fi
if [ -z "$AAPT2" ] && [ -z "$AAPT" ]; then
    echo "error: aapt2/aapt not found. Install Android build-tools." >&2
    exit 1
fi

ZIPALIGN="${ZIPALIGN:-}"
if [ -z "$ZIPALIGN" ]; then
    if [ -n "$BUILD_TOOLS" ] && [ -x "$BUILD_TOOLS/zipalign" ]; then
        ZIPALIGN="$BUILD_TOOLS/zipalign"
    else
        ZIPALIGN="$(command -v zipalign || true)"
    fi
fi
if [ -z "$ZIPALIGN" ]; then
    echo "error: zipalign not found." >&2
    exit 1
fi

D8_BIN=""
if [ -n "$BUILD_TOOLS" ] && [ -x "$BUILD_TOOLS/d8" ]; then
    D8_BIN="$BUILD_TOOLS/d8"
fi

APKSIGNER=""
if [ -n "$BUILD_TOOLS" ] && [ -x "$BUILD_TOOLS/apksigner" ]; then
    APKSIGNER="$BUILD_TOOLS/apksigner"
fi

# ------------------------------------------------------------------- keystore
if [ ! -f "$KEYSTORE" ]; then
    echo "[0/5] Creating local signing keystore"
    mkdir -p "$(dirname "$KEYSTORE")"
    keytool -genkeypair \
        -keystore "$KEYSTORE" \
        -alias "$KEY_ALIAS" \
        -keyalg RSA -keysize 2048 -validity 10000 \
        -storepass "$KS_PASS" -keypass "$KEY_PASS" \
        -dname "CN=Aurora Screensaver, O=Aurora, C=ID" >/dev/null 2>&1
fi

if [ ! -f "$ROOT/res/mipmap-xxxhdpi/ic_launcher.png" ]; then
    echo "[0/5] Generating launcher icon"
    python3 "$TOOLS/gen_icon.py" "$ROOT/res"
fi

rm -rf "$BUILD"
mkdir -p "$BUILD/gen" "$BUILD/classes" "$BUILD/dex" "$BUILD/signer"

# ---------------------------------------------------------------- resources
if [ -n "$AAPT2" ]; then
    echo "[1/5] Packaging resources (aapt2)"
    "$AAPT2" compile --dir "$ROOT/res" -o "$BUILD/res.zip"
    "$AAPT2" link \
        -o "$BUILD/base.apk" \
        -I "$SDK_JAR" \
        --manifest "$ROOT/AndroidManifest.xml" \
        --java "$BUILD/gen" \
        --min-sdk-version 24 \
        --target-sdk-version 29 \
        "$BUILD/res.zip"
else
    echo "[1/5] Packaging resources (aapt)"
    "$AAPT" package -f -m \
        -J "$BUILD/gen" \
        -M "$ROOT/AndroidManifest.xml" \
        -S "$ROOT/res" \
        -I "$SDK_JAR" \
        -F "$BUILD/base.apk" \
        --min-sdk-version 24 \
        --target-sdk-version 29
fi

# ------------------------------------------------------------------- compile
echo "[2/5] Compiling Java (javac)"
find "$ROOT/src" "$BUILD/gen" -name '*.java' > "$BUILD/sources.txt"
javac -encoding UTF-8 -source 8 -target 8 \
    -bootclasspath "$SDK_JAR" -classpath "$SDK_JAR" \
    -d "$BUILD/classes" @"$BUILD/sources.txt"

# ----------------------------------------------------------------------- dex
echo "[3/5] Converting to DEX (d8)"
jar cf "$BUILD/classes.jar" -C "$BUILD/classes" .
if [ -n "$D8_BIN" ]; then
    "$D8_BIN" --release --min-api 24 --lib "$SDK_JAR" \
        --output "$BUILD/dex" "$BUILD/classes.jar"
else
    if [ ! -f "$TOOLS/r8.jar" ]; then
        echo "error: tools/r8.jar not found. Run tools/fetch-tools.sh." >&2
        exit 1
    fi
    java -Xmx1g -cp "$TOOLS/r8.jar" com.android.tools.r8.D8 \
        --release --min-api 24 --lib "$SDK_JAR" \
        --output "$BUILD/dex" "$BUILD/classes.jar"
fi

# --------------------------------------------------------------- package APK
echo "[4/5] Packaging APK and aligning"
(cd "$BUILD/dex" && zip -q -X "$BUILD/base.apk" classes.dex)
"$ZIPALIGN" -f 4 "$BUILD/base.apk" "$BUILD/aligned.apk"

# --------------------------------------------------------------------- sign
echo "[5/5] Signing (v1 + v2 + v3)"
if [ -n "$APKSIGNER" ]; then
    "$APKSIGNER" sign \
        --ks "$KEYSTORE" \
        --ks-key-alias "$KEY_ALIAS" \
        --ks-pass "pass:$KS_PASS" \
        --key-pass "pass:$KEY_PASS" \
        --min-sdk-version 24 \
        --out "$OUT" \
        "$BUILD/aligned.apk"
    "$APKSIGNER" verify --min-sdk-version 24 "$OUT" >/dev/null
else
    if [ ! -f "$TOOLS/apksig.jar" ]; then
        echo "error: tools/apksig.jar not found. Run tools/fetch-tools.sh." >&2
        exit 1
    fi
    javac -cp "$TOOLS/apksig.jar" -d "$BUILD/signer" "$TOOLS/Sign.java"
    java -cp "$TOOLS/apksig.jar:$BUILD/signer" Sign \
        "$BUILD/aligned.apk" "$OUT" \
        "$KEYSTORE" "$KS_PASS" "$KEY_PASS" "$KEY_ALIAS"
fi

echo
ls -lh "$OUT"
echo "Done. Install with: adb install -r \"$OUT\"  (or tap the APK on the phone)"
