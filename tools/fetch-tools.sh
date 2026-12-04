#!/usr/bin/env bash
#
# Download the build tools that are not available as Termux packages.
# Needed for building locally on Termux; the GitHub Actions workflow uses the
# Android SDK instead and does not need this script.
#
set -euo pipefail

TOOLS="$(cd "$(dirname "$0")" && pwd)"
cd "$TOOLS"

fetch() {
    local url="$1" out="$2"
    if [ -s "$out" ]; then
        echo "ok       $out"
        return
    fi
    echo "download $out"
    curl -L --fail --retry 3 --max-time 600 -o "$out" "$url"
}

fetch "https://raw.githubusercontent.com/Sable/android-platforms/master/android-33/android.jar" "android.jar"
fetch "https://maven.google.com/com/android/tools/r8/8.1.56/r8-8.1.56.jar" "r8.jar"
fetch "https://maven.google.com/com/android/tools/build/apksig/8.1.0/apksig-8.1.0.jar" "apksig.jar"
fetch "https://repo1.maven.org/maven2/org/json/json/20240303/json-20240303.jar" "json.jar"

echo
echo "Tools ready in $TOOLS"
echo "Termux also needs aapt and zipalign:  pkg install aapt zipalign"
