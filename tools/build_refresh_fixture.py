#!/usr/bin/env python3
"""Build the unsigned Mediathek refresh integration fixture from the pinned ARMv7 APKM."""

import argparse
import hashlib
import os
from pathlib import Path
import re
import subprocess
import sys
import tempfile
import zipfile

from build_tv_basis import build, native_library, payload_hashes, replace_payload
from verify_baseline import DEX_ENTRY, MIN_API, require, run_build_tool, sha256


SOURCE_ROOT = Path(__file__).resolve().parent.parent
HELPER = "Ltv/applemusic/navigation/library/LibraryRefreshAction;"
SOURCE = SOURCE_ROOT / "navigation/src/android/java/tv/applemusic/navigation/library/LibraryRefreshAction.java"
PATCHER = SOURCE_ROOT / "tools/PatchLibraryRefresh.java"
LIBRARY_CLASS = "Lcom/apple/android/music/library3/LibraryComposeContentFragment;"
REFRESH_ICON = re.compile(r"spec resource 0x7f0807e0 com\.apple\.android\.music:drawable/quickactions_refresh:")
DEX_ADDRESS = re.compile(r"^[0-9a-f]+:")
ABSOLUTE_CODE_ADDRESS = re.compile(r"^\[[0-9a-f]+\]\s*")
TABLE_INDEX = re.compile(r" // (?:method|string|field|type|proto)@[0-9a-f]+")
SOURCE_INDEX = re.compile(r"^source_file_idx\s+: \d+ ")


def compile_helper(java, build_tools, android_jar, directory):
    classes = directory / "classes"
    dex = directory / "dex"
    classes.mkdir()
    dex.mkdir()
    subprocess.run([java, "-m", "jdk.compiler/com.sun.tools.javac.Main", "-source", "8", "-target", "8",
                    "-Xlint:all,-options", "-Werror", "-classpath", android_jar, "-d", classes, SOURCE], check=True)
    run_build_tool(build_tools, "d8", "--min-api", MIN_API, "--lib", android_jar, "--output", dex,
                   *sorted(classes.rglob("*.class")))
    path = dex / "classes.dex"
    instructions = run_build_tool(build_tools, "dexdump", "-d", path)
    declared = set(re.findall(r"^\s*Class descriptor\s+: '([^']+)'", instructions, re.M))
    require(HELPER in declared and all(value == HELPER or value.startswith(HELPER[:-1] + "$") for value in declared),
            "Unexpected classes in the refresh companion DEX")
    require(re.search(r"name\s+: 'append'\n\s+type\s+: '\(Ljava/lang/Object;Ljava/util/List;\)Ljava/util/List;'"
                      r"\n\s+access\s+:\s+0x[0-9a-f]+ \(PUBLIC STATIC\)", instructions),
            "Companion DEX is missing public static append(Object,List):List")
    return path.read_bytes()


def dump_code(build_tools, dex_path):
    dexdump = build_tools.resolve() / "dexdump" if build_tools else "dexdump"
    class_descriptor = ""
    method = ""
    library_instructions = []
    remaining_code = hashlib.sha256()
    # Absolute file offsets and reference table indexes can change during DEX serialization.
    with subprocess.Popen([dexdump, "-d", dex_path], stdout=subprocess.PIPE, text=True, errors="replace") as process:
        for text in process.stdout:
            line = text.strip()
            if line.startswith(("Processing ", "Opened ")):
                continue
            if line.startswith("Class descriptor"):
                class_descriptor = line.rsplit("'", 2)[1]
                method = ""
            elif line.startswith("name "):
                method = line.rsplit("'", 2)[1]
            if class_descriptor == LIBRARY_CLASS and method == "v1":
                if "|04" in line:
                    instruction = line.split("|", 1)[1].split(" // ", 1)[0]
                    if instruction.startswith(("0412: ", "0415: ", "0416: ")):
                        library_instructions.append(instruction)
                continue
            if "|" in line and DEX_ADDRESS.match(line):
                line = line.split("|", 1)[1]
                line = TABLE_INDEX.sub("", ABSOLUTE_CODE_ADDRESS.sub("", line))
            elif line.startswith("source_file_idx"):
                line = SOURCE_INDEX.sub("source_file_idx:", line)
            remaining_code.update((line + "\n").encode())
        require(process.wait() == 0, "Android dexdump could not read the patched DEX")
    return remaining_code.digest(), library_instructions


def verify_patched_call(build_tools, original_path, dex_path):
    original_code, _ = dump_code(build_tools, original_path)
    patched_code, inserted = dump_code(build_tools, dex_path)
    require(original_code == patched_code, "Disassembly changed outside the targeted Library method")
    require(inserted == [
        f"0412: invoke-static {{v0, v7}}, {HELPER}.append:(Ljava/lang/Object;Ljava/util/List;)Ljava/util/List;",
        "0415: move-result-object v7",
        "0416: invoke-virtual/range {v4, v5, v6, v7, v8, v9, v10}, LAa/C;.o:(LO0/i;LS/I0;Ljava/util/List;Lz0/m;II)V",
    ], "Serialized native library renderer hook does not match the app's register contract")


def build_fixture(apkm, output, apkeditor, build_tools, android_jar, java):
    require(output.suffix == ".apk" and not output.exists(), "Choose a new private .apk output path")
    with tempfile.TemporaryDirectory(prefix="apple-tv-refresh-", dir=output.parent) as directory:
        work = Path(directory).resolve()
        basis = work / "basis.apk"
        patch = work / "library-refresh.dex"
        unaligned = work / "unaligned.apk"
        aligned = work / "aligned.apk"

        build(apkm, basis, build_tools, apkeditor, java)
        resources = run_build_tool(build_tools, "aapt", "dump", "resources", basis)
        require(REFRESH_ICON.search(resources), "Original refresh icon resource was not found")
        subprocess.run([java, "-Xmx2g", "-cp", apkeditor, PATCHER, basis, patch], check=True)
        original_dex = work / "classes2.dex"
        with zipfile.ZipFile(basis) as apk:
            original_dex.write_bytes(apk.read("classes2.dex"))
        verify_patched_call(build_tools, original_dex, patch)
        patch_dex = patch.read_bytes()
        helper_dex = compile_helper(java, build_tools, android_jar, work)

        with zipfile.ZipFile(basis) as apk:
            base_hashes = payload_hashes(apk, lambda name: True)
            dex_hashes = payload_hashes(apk, DEX_ENTRY.fullmatch)
            libraries = payload_hashes(apk, native_library)
        replace_payload(basis, unaligned, {"classes2.dex": patch_dex}, dex_hashes, libraries,
                        additions={"classes5.dex": helper_dex})
        run_build_tool(build_tools, "zipalign", "-P", "16", "4", unaligned, aligned)
        run_build_tool(build_tools, "zipalign", "-c", "-P", "16", "4", aligned)

        base_hashes["classes2.dex"] = hashlib.sha256(patch_dex).hexdigest()
        base_hashes["classes5.dex"] = hashlib.sha256(helper_dex).hexdigest()
        with zipfile.ZipFile(aligned) as apk:
            require(payload_hashes(apk, lambda name: True) == base_hashes,
                    "Refresh fixture changed a ZIP entry outside the two expected DEX files")
        aligned.chmod(0o600)
        os.link(aligned, output)
    with output.open("rb") as fixture:
        print(f"Unsigned Mediathek refresh fixture SHA-256 {sha256(fixture)}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("working_apkm", type=Path)
    parser.add_argument("output", type=Path, help="new APK path in a private work directory")
    parser.add_argument("--apkeditor", type=Path, required=True, help="pinned APKEditor 1.4.9 release JAR")
    parser.add_argument("--build-tools", type=Path, help="Android Build Tools directory (35.0.0 or newer, default: PATH)")
    parser.add_argument("--android-jar", type=Path, required=True, help="Android SDK platform android.jar")
    parser.add_argument("--java", default="java", help="JDK 17+ launcher")
    args = parser.parse_args()
    try:
        build_fixture(args.working_apkm, args.output, args.apkeditor, args.build_tools, args.android_jar, args.java)
    except (OSError, ValueError, IndexError, KeyError, subprocess.CalledProcessError, zipfile.BadZipFile) as error:
        print(f"Mediathek refresh fixture build failed: {error}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
