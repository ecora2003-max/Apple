#!/usr/bin/env python3
"""Verify the pinned TV working APKM against the unchanged comparison APKM."""

import argparse
import hashlib
from pathlib import Path
import re
import shutil
import struct
import subprocess
import sys
import tempfile
import zipfile
import zlib


WORKING_SHA256 = "276811f55e91a04857aac8d040970eacbdbafca282898e190ad968e8828e94bd"
ORIGINAL_SHA256 = "08219d7f9ab143e4ca5858964c630e8b197881eff0e8dff0742cdc7510bf4b1c"
TV_CERTIFICATE = "75e7f7ec88f61c0b35114ec6c63f1c45d20fb7ca733c4a6abb481ad7d72d6ff7"
ORIGINAL_CERTIFICATES = {
    "88ba590ec2e1ea33c4458daf59489faee2cef297a9b4071e18cf82ef531100aa",
    "771d8674d3d9837c9edf11b11873443998f19105abcecab425ed9b8e6fefff9b",
}
PACKAGE = "com.apple.android.music"
VERSION = "7.0.0"
VERSION_CODE = "1614"
MIN_API = "30"
DENSITIES = ("ldpi", "mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi", "tvdpi")
WORKING_SPLITS = ("base", "config.armeabi_v7a", *(f"config.{density}" for density in DENSITIES))
EXTRA_ORIGINAL_SPLITS = ("config.arm64_v8a", "config.x86", "config.x86_64")
ABI_BY_SPLIT = {
    "config.armeabi_v7a": ("armeabi-v7a", 1, 40),
    "config.arm64_v8a": ("arm64-v8a", 2, 183),
    "config.x86": ("x86", 1, 3),
    "config.x86_64": ("x86_64", 2, 62),
}
SIGNATURE_ENTRY = re.compile(r"META-INF/(?:MANIFEST\.MF|[^/]+\.(?:SF|RSA|DSA|EC)|SIG-[^/]+)", re.I)
DEX_ENTRY = re.compile(r"classes(?:[2-9]|[1-9][0-9]+)?\.dex")
ATMOS_OFFSET = 0x3BDDF0
OLD_FORMAT_INDEX = 0x6CF8
NEW_FORMAT_INDEX = 0x6CF7
ATMOS_OWNER = b"Lcom/apple/android/music/util/AudioDeviceCapabilities;"
ATMOS_ARG = b"Lcom/google/android/exoplayer2/audio/AudioCapabilities;"


def require(condition, message):
    if not condition:
        raise ValueError(message)


def sha256(stream):
    digest = hashlib.sha256()
    for block in iter(lambda: stream.read(1024 * 1024), b""):
        digest.update(block)
    return digest.hexdigest()


def check_archive_hash(path, expected):
    with path.open("rb") as stream:
        require(sha256(stream) == expected, f"{path.name}: unexpected SHA-256, expected {expected}")


def extract_splits(path, split_ids, target):
    target.mkdir()
    with zipfile.ZipFile(path) as archive:
        expected = {f"{'base' if split == 'base' else 'split_' + split}.apk": split for split in split_ids}
        actual = [name for name in archive.namelist() if name.endswith(".apk")]
        require(len(actual) == len(expected) and set(actual) == set(expected), f"{path.name}: unexpected split set")
        for name, split in expected.items():
            with archive.open(name) as source, (target / f"{split}.apk").open("wb") as output:
                shutil.copyfileobj(source, output)


def run_build_tool(directory, utility, *args):
    binary = directory.resolve() / utility if directory else utility
    result = subprocess.run([binary, *args], capture_output=True, text=True, check=False)
    require(result.returncode == 0, f"{utility} failed for {args[-1]}\n{result.stdout}{result.stderr}")
    return result.stdout


def verify_manifest_and_signatures(build_tools, apk, split, original):
    badging = run_build_tool(build_tools, "aapt", "dump", "badging", apk)
    package = next((line for line in badging.splitlines() if line.startswith("package:")), "")
    attributes = dict(re.findall(r"(\w+)='([^']*)'", package))
    require(attributes.get("name") == PACKAGE and attributes.get("versionCode") == VERSION_CODE,
            f"{split}: unexpected package or version code")
    if split == "base":
        require("split" not in attributes and attributes.get("versionName") == VERSION
                and f"sdkVersion:'{MIN_API}'" in badging.splitlines(), "base: unexpected version or minimum API")
    else:
        require(attributes.get("split") == split, f"{split}: unexpected manifest split ID")
    certificates = run_build_tool(build_tools, "apksigner", "verify", "--min-sdk-version", MIN_API,
                                  "--print-certs", apk)
    signers = set(re.findall(r"^Signer .+ certificate SHA-256 digest: ([0-9a-f]{64})$", certificates, re.M))
    require(signers == (ORIGINAL_CERTIFICATES if original else {TV_CERTIFICATE}), f"{split}: unexpected APK signer")
    if not original:
        run_build_tool(build_tools, "zipalign", "-c", "-P", "16", "4", apk)


def inspect_payload(archive, split):
    entries = [info for info in archive.infolist() if not info.is_dir()]
    require(len(entries) == len({info.filename for info in entries}), f"{split}: duplicate payload entry")
    abi = ABI_BY_SPLIT.get(split)
    libraries = [info for info in entries if info.filename.startswith("lib/") and info.filename.endswith(".so")]
    require(bool(libraries) == bool(abi), f"{split}: unexpected native library presence")
    if abi:
        name, elf_class, elf_machine = abi
        for info in libraries:
            with archive.open(info) as library:
                header = library.read(20)
            require(info.filename.startswith(f"lib/{name}/") and header[:6] == b"\x7fELF" + bytes((elf_class, 1))
                    and struct.unpack_from("<H", header, 18)[0] == elf_machine,
                    f"{split}: invalid ELF ABI for {info.filename}")
    payload = {}
    for info in entries:
        if info.filename == "stamp-cert-sha256" or SIGNATURE_ENTRY.fullmatch(info.filename):
            continue
        with archive.open(info) as entry:
            payload[info.filename] = sha256(entry)
    return payload, len(libraries)


def u32(data, offset):
    return struct.unpack_from("<I", data, offset)[0]


def uleb128(data, offset):
    value = 0
    for shift in (0, 7, 14, 21, 28):
        octet = data[offset]
        offset += 1
        value |= (octet & 127) << shift
        if octet < 128:
            return value, offset
    raise ValueError("DEX contains an invalid LEB128 value")


def dex_string(data, index):
    offset = u32(data, u32(data, 60) + index * 4)
    _, offset = uleb128(data, offset)
    return data[offset:data.index(0, offset)]


def dex_type(data, index):
    return dex_string(data, u32(data, u32(data, 68) + index * 4))


def dex_atmos_method(data):
    class_defs_size, class_defs_offset = struct.unpack_from("<II", data, 96)
    for class_offset in range(class_defs_offset, class_defs_offset + 32 * class_defs_size, 32):
        if dex_type(data, u32(data, class_offset)) != ATMOS_OWNER:
            continue
        cursor = u32(data, class_offset + 24)
        require(cursor != 0, "Atmos owner has no class data")
        counts = []
        for _ in range(4):
            count, cursor = uleb128(data, cursor)
            counts.append(count)
        for _ in range(2 * (counts[0] + counts[1])):
            _, cursor = uleb128(data, cursor)
        for count in counts[2:]:
            method_index = 0
            for _ in range(count):
                delta, cursor = uleb128(data, cursor)
                method_index += delta
                _, cursor = uleb128(data, cursor)
                code_offset, cursor = uleb128(data, cursor)
                method_offset = u32(data, 92) + method_index * 8
                _, proto, name = struct.unpack_from("<HHI", data, method_offset)
                if dex_string(data, name) != b"isDolbyAtmosAvailable":
                    continue
                _, return_type, parameters = struct.unpack_from("<III", data, u32(data, 76) + proto * 12)
                if dex_type(data, return_type) == b"Z" and parameters and u32(data, parameters) == 1:
                    arg_index = struct.unpack_from("<H", data, parameters + 4)[0]
                    if dex_type(data, arg_index) == ATMOS_ARG:
                        yield code_offset


def verify_atmos(original_dex, working_dex):
    for dex in (original_dex, working_dex):
        require(dex[:4] == b"dex\n" and u32(dex, 32) == len(dex)
                and dex[12:32] == hashlib.sha1(dex[32:]).digest() and u32(dex, 8) == zlib.adler32(dex[12:]),
                "classes3.dex: incorrect DEX header or checksum")
        methods = list(dex_atmos_method(dex))
        require(len(methods) == 1 and methods[0] != 0, "classes3.dex: expected one exact Atmos method with code")
        start = methods[0] + 16
        end = start + 2 * u32(dex, methods[0] + 12)
        require(start <= ATMOS_OFFSET <= end - 4 and (ATMOS_OFFSET - start) % 2 == 0
                and dex[ATMOS_OFFSET] == 0x1A, "classes3.dex: expected const-string in the Atmos method")

    require(dex_string(original_dex, OLD_FORMAT_INDEX) == b"audio/eac3-joc"
            and dex_string(working_dex, NEW_FORMAT_INDEX) == b"audio/eac3"
            and struct.unpack_from("<H", original_dex, ATMOS_OFFSET + 2)[0] == OLD_FORMAT_INDEX,
            "classes3.dex: unexpected original or target MIME string")
    expected = bytearray(original_dex)
    struct.pack_into("<H", expected, ATMOS_OFFSET + 2, NEW_FORMAT_INDEX)
    expected[12:32] = hashlib.sha1(expected[32:]).digest()
    struct.pack_into("<I", expected, 8, zlib.adler32(expected[12:]))
    require(working_dex == expected, "classes3.dex: content differs beyond the documented Atmos patch")


def verify(working_path, original_path, build_tools):
    check_archive_hash(working_path, WORKING_SHA256)
    check_archive_hash(original_path, ORIGINAL_SHA256)
    print("Verified both pinned archive SHA-256 hashes")
    with tempfile.TemporaryDirectory(prefix="apple-tv-baseline-") as directory:
        root = Path(directory)
        extract_splits(working_path, WORKING_SPLITS, root / "working")
        extract_splits(original_path, (*WORKING_SPLITS, *EXTRA_ORIGINAL_SPLITS), root / "original")

        for split in WORKING_SPLITS:
            original = root / "original" / f"{split}.apk"
            working = root / "working" / f"{split}.apk"
            verify_manifest_and_signatures(build_tools, original, split, original=True)
            verify_manifest_and_signatures(build_tools, working, split, original=False)
            with zipfile.ZipFile(original) as original_apk, zipfile.ZipFile(working) as working_apk:
                before, _ = inspect_payload(original_apk, split)
                after, libraries = inspect_payload(working_apk, split)
                require(before.keys() == after.keys(), f"{split}: unexpected payload additions or removals")
                changed = {name for name in after if before[name] != after[name]}
                require(changed == ({"classes3.dex"} if split == "base" else set()),
                        f"{split}: unexpected differing payloads: {sorted(changed)}")
                if split == "base":
                    verify_atmos(original_apk.read("classes3.dex"), working_apk.read("classes3.dex"))
                dex_entries = [name for name in after if DEX_ENTRY.fullmatch(name)]
                require(len(dex_entries) == (4 if split == "base" else 0), f"{split}: unexpected DEX count")
                for name in dex_entries:
                    dex = working_apk.read(name)
                    require(b"tv/local/applemusic/TvControls" not in dex and b"AppleMusicTvFocus" not in dex,
                            f"{split}/{name}: legacy navigation marker found")
            print(f"Verified {split}: original/TV signers, ARMv7 basis alignment, {libraries} ELF libraries, {len(after)} payload entries")

        for split in EXTRA_ORIGINAL_SPLITS:
            original = root / "original" / f"{split}.apk"
            verify_manifest_and_signatures(build_tools, original, split, original=True)
            with zipfile.ZipFile(original) as archive:
                _, libraries = inspect_payload(archive, split)
            print(f"Verified original-only {split}: manifest, original signers, {libraries} ELF libraries")

    print("Verified exact Atmos method patch and absence of the legacy TvControls hook in the pinned static inputs")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("working_apkm", type=Path, help="pinned Atmos ARMv7 working archive")
    parser.add_argument("original_apkm", type=Path, help="unchanged full archive used only for comparison")
    parser.add_argument("--build-tools", type=Path, help="Android Build Tools directory (35.0.0 or newer, default: PATH)")
    args = parser.parse_args()
    try:
        verify(args.working_apkm, args.original_apkm, args.build_tools)
    except (OSError, ValueError, IndexError, struct.error, zipfile.BadZipFile) as error:
        print(f"Baseline verification failed: {error}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
