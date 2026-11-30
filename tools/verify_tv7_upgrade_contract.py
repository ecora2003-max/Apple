#!/usr/bin/env python3
"""Read-only preflight for a TV.7 -> W19 emulator-only upgrade fixture."""
import argparse
import hashlib
from pathlib import Path
import re
import struct
import tempfile
import zipfile

from build_tv_basis import native_library, payload_hashes
from verify_baseline import PACKAGE, SIGNATURE_ENTRY, TV_CERTIFICATE, check_archive_hash, require, run_build_tool

TV7 = "c6d4ed4c5fc0b5aabf62a773112b25d35a1658147506e95fcb1b085a09bf8259"
W19 = "1f55b791c258b0f1fbf2c76bfb206963305d5b835097204df2a072de5096bab6"
W19_UNSIGNED = "2af2a06b33810fe6060376586c50447a67e59bf55062ad788312e5043d8fdd76"
MANIFEST = "AndroidManifest.xml"
W19_MANIFEST = "69f0d62e8ca44833d2e7efdb7b627b5f153d7772014e609c01b99195891d502e"
TEST_MANIFEST = "f8f19aada50a24f7c8bec7ac543a3f9239348019b5f2d0328f9a85cd5ad91b4a"
SHARED_UID = '    A: android:sharedUserId(0x0101000b)="com.apple.android" (Raw: "com.apple.android")'


def proposed_manifest(original):
    require(hashlib.sha256(original).hexdigest() == W19_MANIFEST, "Unexpected W19 manifest")
    # Typed root attribute android:versionCode, independently cross-checked by aapt below.
    offset = 0x6a0c
    require(struct.unpack_from("<II", original, offset - 4) == (0x10000008, 1614), "Unexpected AXML integer")
    changed = bytearray(original)
    struct.pack_into("<I", changed, offset, 1622)
    require(hashlib.sha256(changed).hexdigest() == TEST_MANIFEST, "Unexpected proposed manifest")
    return bytes(changed)


def verify_tree(before, after):
    old = "    A: android:versionCode(0x0101021b)=(type 0x10)0x64e"
    new = old.replace("0x64e", "0x656")
    require(before.splitlines().count(old) == 1 and before.splitlines().count(SHARED_UID) == 1
            and "versionCodeMajor" not in before and before.replace(old, new) == after,
            "Decoded manifest must differ only in root android:versionCode")


def signed_identity(tools, path, code, name):
    info = run_build_tool(tools, "aapt", "dump", "badging", path).splitlines()
    package = next((line for line in info if line.startswith("package: ")), "")
    attrs = dict(re.findall(r"(\w+)='([^']*)'", package))
    require(attrs.get("name") == PACKAGE and "split" not in attrs and attrs.get("versionCode") == code
            and attrs.get("versionName") == name and "sdkVersion:'30'" in info and "targetSdkVersion:'36'" in info
            and "native-code: 'armeabi-v7a'" in info and any(s.startswith(
                f"leanback-launchable-activity: name='{PACKAGE}.common.MainActivity'") for s in info),
            "Unexpected signed package, version, SDK, launcher or ABI")
    cert = run_build_tool(tools, "apksigner", "verify", "--min-sdk-version", "30", "--verbose", "--print-certs", path)
    require("Number of signers: 1" in cert.splitlines()
            and "Verified using v3 scheme (APK Signature Scheme v3): true" in cert.splitlines()
            and re.findall(r"^Signer #\d+ certificate SHA-256 digest: ([0-9a-f]{64})$", cert, re.M) == [TV_CERTIFICATE],
            "Unexpected APK signer")
    run_build_tool(tools, "zipalign", "-c", "-P", "16", "4", path)


def libraries(apk):
    with zipfile.ZipFile(apk) as archive:
        names = archive.namelist()
        require(len(names) == len(set(names)), "Duplicate ZIP entries")
        libs = payload_hashes(archive, native_library)
        require(len(libs) == 25 and all(name.startswith("lib/armeabi-v7a/") for name in libs),
                "Unexpected native library set")
        for name in libs:
            with archive.open(name) as elf:
                header = elf.read(20)
            require(header.startswith(b"\x7fELF\x01\x01\x01") and header[18:20] == b"\x28\x00",
                    "Expected little-endian ARM ELF32")
        return libs


def verify_candidate_payload(source, target, manifest):
    require(len(target.namelist()) == len(set(target.namelist())) and target.read(MANIFEST) == manifest,
            "Duplicate candidate entries or unexpected binary manifest")

    def compression(archive):
        return {item.filename: item.compress_type for item in archive.infolist()
                if not SIGNATURE_ENTRY.fullmatch(item.filename)}

    def retained(name):
        return name != MANIFEST and not SIGNATURE_ENTRY.fullmatch(name)

    require(compression(source) == compression(target) and payload_hashes(source, retained) == payload_hashes(target, retained),
            "Candidate differs from W19 outside the manifest and signature metadata")


def verify(tools, old, unsigned, signed, candidate=None, expected_hash=None):
    check_archive_hash(old, TV7)
    check_archive_hash(unsigned, W19_UNSIGNED)
    check_archive_hash(signed, W19)
    signed_identity(tools, old, "1621", "7.0.0-TV.7")
    signed_identity(tools, signed, "1614", "7.0.0")
    old_tree = run_build_tool(tools, "aapt", "dump", "xmltree", old, MANIFEST)
    require(old_tree.splitlines().count(SHARED_UID) == 1 and "versionCodeMajor" not in old_tree,
            "Unexpected predecessor shared UID or major version")
    require(libraries(old) == libraries(unsigned), "ARMv7 payload changed")
    with zipfile.ZipFile(unsigned) as source:
        changed = proposed_manifest(source.read(MANIFEST))
    tree = run_build_tool(tools, "aapt", "dump", "xmltree", unsigned, MANIFEST)
    with tempfile.TemporaryDirectory() as folder:
        # For independent Android binary XML parsing only. Contains no application payload.
        xml_archive = Path(folder) / "manifest.zip"
        with zipfile.ZipFile(xml_archive, "w") as archive:
            archive.writestr(MANIFEST, changed)
        verify_tree(tree, run_build_tool(tools, "aapt", "dump", "xmltree", xml_archive, MANIFEST))
    if candidate is None:
        return
    require(expected_hash is not None and re.fullmatch("[0-9a-f]{64}", expected_hash), "Supply exact candidate SHA-256")
    check_archive_hash(candidate, expected_hash)
    signed_identity(tools, candidate, "1622", "7.0.0")
    verify_tree(tree, run_build_tool(tools, "aapt", "dump", "xmltree", candidate, MANIFEST))
    with zipfile.ZipFile(unsigned) as source, zipfile.ZipFile(candidate) as target:
        verify_candidate_payload(source, target, changed)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--build-tools", type=Path, required=True)
    parser.add_argument("tv7", type=Path)
    parser.add_argument("w19_unsigned", type=Path)
    parser.add_argument("w19_signed", type=Path)
    parser.add_argument("--signed-upgrade", type=Path, help="Optional later signed emulator fixture")
    parser.add_argument("--signed-sha256", help="Required with --signed-upgrade")
    args = parser.parse_args()
    require((args.signed_upgrade is None) == (args.signed_sha256 is None), "Provide candidate and hash together")
    verify(args.build_tools, args.tv7, args.w19_unsigned, args.w19_signed, args.signed_upgrade, args.signed_sha256)
    print("Verified TV.7/W19 and the manifest-only emulator variant; no install or persistence test performed.")
