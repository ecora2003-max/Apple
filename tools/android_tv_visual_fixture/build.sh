#!/usr/bin/env bash
set -euo pipefail
umask 077

if [[ $# != 1 ]]; then
    echo "Usage: $0 /private/output.apk" >&2
    exit 2
fi

sdk=${ANDROID_SDK_ROOT:-${ANDROID_HOME:?Set ANDROID_SDK_ROOT or ANDROID_HOME}}
build_tools="$sdk/build-tools/35.0.0"
platform="$sdk/platforms/android-34/android.jar"
src=$(cd "$(dirname "$0")" && pwd)
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
mkdir "$work/classes" "$work/dex"

javac -source 8 -target 8 -Xlint:-options -classpath "$platform" -d "$work/classes" "$src/VisualFixture.java"
jar cf "$work/classes.jar" -C "$work/classes" .
"$build_tools/d8" --min-api 30 --lib "$platform" --output "$work/dex" "$work/classes.jar"
"$build_tools/aapt" package -f -M "$src/AndroidManifest.xml" -I "$platform" -F "$work/fixture.apk"
(cd "$work/dex" && "$build_tools/aapt" add "$work/fixture.apk" classes.dex)
"$build_tools/zipalign" -f 4 "$work/fixture.apk" "$work/aligned.apk"
keytool -genkeypair -keystore "$work/fixture.p12" -storetype PKCS12 -alias test \
    -storepass throwaway -keypass throwaway -dname "CN=Disposable TV visual fixture" \
    -keyalg RSA -keysize 2048 -validity 2
"$build_tools/apksigner" sign --ks "$work/fixture.p12" --ks-pass pass:throwaway \
    --out "$1" "$work/aligned.apk"
"$build_tools/apksigner" verify "$1"
