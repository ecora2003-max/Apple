#!/usr/bin/env bash
set -euo pipefail

if [[ "$#" != 2 ]]; then
    printf 'Usage: %s ANDROID_JAR BUILD_TOOLS_DIRECTORY\n' "$0" >&2
    exit 2
fi

android_jar="$(realpath -- "$1")"
d8="$(realpath -- "$2/d8")"
repo_root="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
check_dir="$(mktemp -d)"
trap 'rm -rf -- "$check_dir"' EXIT

cd "$repo_root"
mkdir -p "$check_dir/classes" "$check_dir/dex"
mapfile -d '' -t source_files < <(find navigation/src/main/java navigation/src/android/java -name '*.java' -print0)
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -Xlint:all,-options -Werror \
    -classpath "$android_jar" -d "$check_dir/classes" "${source_files[@]}"
mapfile -d '' -t class_files < <(find "$check_dir/classes" -name '*.class' -print0)
"$d8" --min-api 30 --lib "$android_jar" --output "$check_dir/dex" "${class_files[@]}"
test -s "$check_dir/dex/classes.dex"
printf 'Android SDK compilation and D8 API 30 check passed.\n'
