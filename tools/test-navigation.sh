#!/usr/bin/env bash
set -euo pipefail

repo_root="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
test_classes="$(mktemp -d)"
trap 'rm -rf -- "$test_classes"' EXIT

cd "$repo_root"
mapfile -d '' -t source_files < <(find navigation/src/main/java navigation/src/test/java -name '*.java' -print0)
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -Xlint:all,-options -Werror \
    -d "$test_classes" "${source_files[@]}"

while IFS= read -r -d '' test_file; do
    test_class="${test_file#navigation/src/test/java/}"
    test_class="${test_class%.java}"
    java -ea -cp "$test_classes" "${test_class//\//.}"
done < <(find navigation/src/test/java -name '*Test.java' -print0 | sort -z)
