#!/usr/bin/env python3
"""Build an unsigned TV-compatibility APK from the pinned Atmos ARMv7 archive."""

import argparse
from copy import copy
import hashlib
import os
from pathlib import Path
import shutil
import struct
import subprocess
import sys
import tempfile
import zipfile
import zlib

from verify_baseline import (
    DEX_ENTRY,
    MIN_API,
    PACKAGE,
    SIGNATURE_ENTRY,
    VERSION,
    VERSION_CODE,
    WORKING_SHA256,
    WORKING_SPLITS,
    check_archive_hash,
    extract_splits,
    require,
    run_build_tool,
    sha256,
)


APKEDITOR_SHA256 = "a9cd40df818845456be6d696de6110c89edf4b0a0580cb83438ed6b25a366e67"
MAIN_ACTIVITY_DEX = "classes2.dex"
COMPANION_DEX = "classes5.dex"
PROJECT_ZIP_TIMESTAMP = (1980, 1, 1, 0, 0, 0)
ORIENTATION_CONTEXT_OFFSET = 0x2C9F3A
ORIENTATION_CONTEXT = bytes.fromhex("12f8 3809 0400 0189 2802 1279 6e20 3d17 9000")
ORIENTATION_VALUE_OFFSETS = (0x2C9F40, 0x2C9F44)
CONST_V9_LANDSCAPE = bytes.fromhex("1209")
MERGE_METADATA = {"AndroidManifest.xml", "resources.arsc", "res/xml/splits0.xml", "stamp-cert-sha256"}


def patch_main_activity_orientation(original):
    # Both paths to Activity.setRequestedOrientation(v9) retain their control flow.
    start = ORIENTATION_CONTEXT_OFFSET
    require(original[start:start + len(ORIENTATION_CONTEXT)] == ORIENTATION_CONTEXT,
            "MainActivity.onCreate orientation instructions do not match the pinned input")
    modified = bytearray(original)
    for offset in ORIENTATION_VALUE_OFFSETS:
        modified[offset:offset + len(CONST_V9_LANDSCAPE)] = CONST_V9_LANDSCAPE
    modified[12:32] = hashlib.sha1(modified[32:]).digest()
    struct.pack_into("<I", modified, 8, zlib.adler32(modified[12:]))
    return modified


def payload_hashes(apk, predicate):
    values = {}
    for entry in apk.infolist():
        if predicate(entry.filename) and not entry.is_dir():
            require(entry.filename not in values, f"Duplicate entry {entry.filename}")
            with apk.open(entry) as stream:
                values[entry.filename] = sha256(stream)
    return values


def native_library(name):
    return name.startswith("lib/") and name.endswith(".so")


def retained_payload(name):
    return name not in MERGE_METADATA and name != MAIN_ACTIVITY_DEX and not SIGNATURE_ENTRY.fullmatch(name)


def configurations(build_tools, apk):
    return set(run_build_tool(build_tools, "aapt", "dump", "configurations", apk).splitlines())


def source_payload(splits, build_tools):
    resource_configurations = set()
    retained = set()
    for split in WORKING_SPLITS:
        path = splits / f"{split}.apk"
        resource_configurations.update(configurations(build_tools, path))
        with zipfile.ZipFile(path) as apk:
            retained.update(payload_hashes(apk, retained_payload).values())
    with zipfile.ZipFile(splits / "base.apk") as base:
        dex_hashes = payload_hashes(base, DEX_ENTRY.fullmatch)
        patched_dex = patch_main_activity_orientation(base.read(MAIN_ACTIVITY_DEX))
    with zipfile.ZipFile(splits / "config.armeabi_v7a.apk") as arm:
        libraries = payload_hashes(arm, native_library)
    require(len(dex_hashes) == 4 and len(libraries) == 25, "Pinned DEX or ARMv7 payload is incomplete")
    return dex_hashes, patched_dex, libraries, retained, resource_configurations


def is_signature_metadata(name):
    return name == "stamp-cert-sha256" or SIGNATURE_ENTRY.fullmatch(name) is not None


def replace_payload(merged_path, output_path, replacements, dex_hashes, libraries, additions=None):
    additions = additions or {}
    require(not any(is_signature_metadata(name) for name in replacements.keys() | additions.keys()),
            "Cannot write signature metadata to an unsigned APK")
    with zipfile.ZipFile(merged_path) as merged:
        require(payload_hashes(merged, DEX_ENTRY.fullmatch) == dex_hashes, "Split merger modified the DEX payload")
        require(payload_hashes(merged, native_library) == libraries, "Split merger modified the native libraries")
        require(len(merged.namelist()) == len(set(merged.namelist())), "Split merger emitted duplicate entries")
        require(replacements.keys() <= set(merged.namelist()), "Split merger omitted a required input")
        require(additions.keys().isdisjoint(merged.namelist()), "An added ZIP entry already exists")
        with zipfile.ZipFile(output_path, "w") as output:
            for entry in merged.infolist():
                name = entry.filename
                if is_signature_metadata(name):
                    continue
                destination = copy(entry)
                if name in replacements:
                    if name == COMPANION_DEX:
                        destination.date_time = PROJECT_ZIP_TIMESTAMP
                    output.writestr(destination, replacements[name])
                else:
                    with merged.open(entry) as original, output.open(destination, "w") as target:
                        shutil.copyfileobj(original, target)
            for name, payload in additions.items():
                destination = zipfile.ZipInfo(name, PROJECT_ZIP_TIMESTAMP)
                output.writestr(destination, payload, compress_type=zipfile.ZIP_DEFLATED)


def verify_output(path, build_tools, dex_hashes, libraries, retained, resource_configurations):
    run_build_tool(build_tools, "zipalign", "-c", "-P", "16", "4", path)
    badging = run_build_tool(build_tools, "aapt", "dump", "badging", path)
    lines = [line.strip() for line in badging.splitlines()]
    package = next((line for line in lines if line.startswith("package:")), "")
    require(f"name='{PACKAGE}' versionCode='{VERSION_CODE}' versionName='{VERSION}'" in package
            and " split=" not in package and f"sdkVersion:'{MIN_API}'" in lines
            and "native-code: 'armeabi-v7a'" in lines, "Built APK has unexpected identity or ABI")
    require(any(line.startswith("leanback-launchable-activity: name='com.apple.android.music.common.MainActivity'")
                for line in lines)
            and "uses-feature-not-required: name='android.software.leanback'" in lines
            and "uses-feature-not-required: name='android.hardware.touchscreen'" in lines,
            "Built APK is missing its TV launcher or optional feature declarations")
    manifest = run_build_tool(build_tools, "aapt", "dump", "xmltree", path, "AndroidManifest.xml")
    main = manifest.split('="com.apple.android.music.common.MainActivity"', 1)[1].split("E: intent-filter", 1)[0]
    require("android:screenOrientation(0x0101001e)=(type 0x10)0x0" in main, "Missing landscape activity flag")
    require("android:requiredSplitTypes" not in manifest and "android:isSplitRequired" not in manifest,
            "Built APK still requires Android split packages")
    require(configurations(build_tools, path) == resource_configurations, "Built APK altered resource configurations")
    with zipfile.ZipFile(path) as output:
        require(output.testzip() is None, "Built APK ZIP data failed verification")
        require(payload_hashes(output, DEX_ENTRY.fullmatch) == dex_hashes, "Built APK has unexpected DEX changes")
        require(payload_hashes(output, native_library) == libraries, "Built APK has unexpected native library changes")
        require(set(payload_hashes(output, retained_payload).values()) == retained,
                "Built APK modified functional resource or payload bytes")


def build(apkm, output, tools, apkeditor, java):
    check_archive_hash(apkm, WORKING_SHA256)
    check_archive_hash(apkeditor, APKEDITOR_SHA256)
    require(output.suffix == ".apk" and not output.exists(), "Choose a new .apk output path")
    manifest_editor = Path(__file__).with_name("TvManifest.java").resolve()
    with tempfile.TemporaryDirectory(prefix="apple-tv-basis-", dir=output.parent) as directory:
        work = Path(directory).resolve()
        splits = work / "splits"
        merged = work / "merged.apk"
        manifest = work / "AndroidManifest.xml"
        unaligned = work / "unaligned.apk"
        aligned = work / "aligned.apk"

        extract_splits(apkm, WORKING_SPLITS, splits)
        dex_hashes, modified_dex, libraries, retained, resource_configurations = source_payload(splits, tools)
        subprocess.run([java, "-jar", apkeditor, "m", "-i", splits, "-o", merged, "-validate-modules"], check=True)
        subprocess.run([java, "-cp", apkeditor, manifest_editor, merged, manifest], check=True)
        replacements = {"AndroidManifest.xml": manifest.read_bytes(), MAIN_ACTIVITY_DEX: modified_dex}
        replace_payload(merged, unaligned, replacements, dex_hashes, libraries)
        run_build_tool(tools, "zipalign", "-P", "16", "4", unaligned, aligned)

        dex_hashes[MAIN_ACTIVITY_DEX] = hashlib.sha256(modified_dex).hexdigest()
        verify_output(aligned, tools, dex_hashes, libraries, retained, resource_configurations)
        aligned.chmod(0o600)
        os.link(aligned, output)
    with output.open("rb") as assembled:
        print(f"Unsigned TV compatibility base SHA-256 {sha256(assembled)}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("working_apkm", type=Path)
    parser.add_argument("output", type=Path, help="new APK path in a private work directory")
    parser.add_argument("--apkeditor", type=Path, required=True, help="pinned APKEditor 1.4.9 release JAR")
    parser.add_argument("--build-tools", type=Path, help="Android Build Tools directory (35.0.0 or newer, default: PATH)")
    parser.add_argument("--java", default="java", help="JDK 17+ launcher")
    args = parser.parse_args()
    try:
        build(args.working_apkm, args.output, args.build_tools, args.apkeditor, args.java)
    except (OSError, ValueError, IndexError, KeyError, subprocess.CalledProcessError, zipfile.BadZipFile) as error:
        print(f"TV compatibility base build failed: {error}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
