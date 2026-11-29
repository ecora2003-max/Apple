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
compiler="$sdk/ndk/27.3.13750724/toolchains/llvm/prebuilt/linux-x86_64/bin/armv7a-linux-androideabi30-clang"
src=$(cd "$(dirname "$0")" && pwd)
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
mkdir "$work/classes" "$work/dex"

javac -source 8 -target 8 -Xlint:-options -classpath "$platform" -d "$work/classes" "$src/ArmProbe.java"
jar cf "$work/classes.jar" -C "$work/classes" .
"$build_tools/d8" --min-api 30 --lib "$platform" --output "$work/dex" "$work/classes.jar"
"$compiler" -Wall -Wextra -Wno-unused-parameter -Werror -shared -fPIC "$src/native.c" \
    -o "$work/libtv_arm_probe.so"
"$build_tools/aapt" package -f -M "$src/AndroidManifest.xml" -I "$platform" -F "$work/probe.apk"
python3 - "$work" <<'PY'
import sys
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile

work = Path(sys.argv[1])
with ZipFile(work / "probe.apk", "a", compression=ZIP_DEFLATED) as apk:
    apk.write(work / "dex/classes.dex", "classes.dex")
    apk.write(work / "libtv_arm_probe.so", "lib/armeabi-v7a/libtv_arm_probe.so")
PY
"$build_tools/zipalign" -f -P 16 4 "$work/probe.apk" "$work/aligned.apk"
keytool -genkeypair -keystore "$work/probe.p12" -storetype PKCS12 -alias test \
    -storepass throwaway -keypass throwaway -dname "CN=Disposable ARMv7 probe" \
    -keyalg RSA -keysize 2048 -validity 2
"$build_tools/apksigner" sign --ks "$work/probe.p12" --ks-pass pass:throwaway \
    --out "$1" "$work/aligned.apk"
"$build_tools/apksigner" verify "$1"
