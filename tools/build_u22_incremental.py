#!/usr/bin/env python3
"""Build an upgrade-capable U22 candidate from the exact private signed U21 fixture."""
import argparse
import hashlib
from pathlib import Path
import shutil
import struct
import tempfile
import zipfile
import zlib

from build_tv_basis import PROJECT_ZIP_TIMESTAMP, is_signature_metadata
from build_navigation_fixture import (
    DEX_ENTRY, bridge_references, compile_navigation, native_library, payload_hashes,
    replace_payload, require, run_build_tool, sha256, verify_library_reorder_arity,
)
from build_tv7_upgrade_fixture import publish_verified

from verify_tv7_upgrade_contract import MANIFEST, proposed_manifest, signed_identity, verify_tree

U21_SHA = "42c074c9d7fefb37fcb4854db294ce3c7082c1c7eca52189e74b766dca2f0278"
U21_MANIFEST = "93a94a62e6ff29f4793fb03ab8638e050cf5b0daf5302ef49757fe10e3a02596"
PREVIOUS_CODE = 1623
VERSION_CODE = 1624
COMPANION = "classes5.dex"


def upgrade_manifest(original):
    # Prove the actual signed U21 manifest and normalize only its known typed version field.
    require(hashlib.sha256(original).hexdigest() == U21_MANIFEST, "Unexpected U21 manifest")
    require(struct.unpack_from("<II", original, 0x6a08) == (0x10000008, PREVIOUS_CODE),
            "Unexpected U21 typed version field")
    changed = bytearray(original)
    struct.pack_into("<I", changed, 0x6a0c, 1614)
    proposed_manifest(bytes(changed))
    struct.pack_into("<I", changed, 0x6a0c, VERSION_CODE)
    return bytes(changed)


def verify_replacement(source, result, new_companion, manifest):
    require(len(result.namelist()) == len(set(result.namelist())) and result.testzip() is None,
            "Invalid rebuilt APK ZIP")
    require(not any(is_signature_metadata(name) for name in source.namelist()),
            "Unexpected v1 signature or source-stamp entries in pinned U21")
    expected = payload_hashes(source, lambda _: True)
    expected[COMPANION] = hashlib.sha256(new_companion).hexdigest()
    expected[MANIFEST] = hashlib.sha256(manifest).hexdigest()
    require(payload_hashes(result, lambda _: True) == expected, "Payload outside own companion and root version changed")
    require({v.filename: v.compress_type for v in result.infolist()} ==
            {v.filename: v.compress_type for v in source.infolist()}, "APK compression changed")
    require(source.namelist() == result.namelist(), "APK ZIP entry order changed")
    require(all(source.getinfo(name).date_time == result.getinfo(name).date_time
                for name in source.namelist() if name != COMPANION),
            "Non-companion APK ZIP timestamp changed")
    require(result.getinfo(COMPANION).date_time == PROJECT_ZIP_TIMESTAMP,
            "Companion ZIP timestamp changed")


def snapshot_input(prior, snapshot):
    # Every later inventory, rebuild and comparison refers to the same verified private copy.
    with prior.open("rb") as source, snapshot.open("xb") as dest:
        shutil.copyfileobj(source, dest)
    with snapshot.open("rb") as stream:
        require(sha256(stream) == U21_SHA, "U21 archive hash mismatch")
    snapshot.chmod(0o400)


def advance(prior, output, bt, jar, java):
    require(prior.is_file() and prior.suffix == ".apk", "Expected private U21 fixture")
    require(output.suffix == ".apk" and not output.exists() and output.parent.is_dir(),
            "Choose a new private output APK")
    require(shutil.disk_usage(output.parent).free >= 700 * 1024 ** 2,
            "Insufficient private workspace for verified companion replacement")
    with tempfile.TemporaryDirectory(prefix="u22-incremental-", dir=output.parent) as folder:
        work = Path(folder)
        snapshot = work / "verified-u21.apk"
        snapshot_input(prior, snapshot)
        signed_identity(bt, snapshot, str(PREVIOUS_CODE), "7.0.0")
        with zipfile.ZipFile(snapshot) as source:
            require(len(source.namelist()) == len(set(source.namelist())) and source.testzip() is None,
                    "Pinned U21 ZIP integrity failed")
            dex = payload_hashes(source, DEX_ENTRY.fullmatch)
            libs = payload_hashes(source, native_library)
            require(set(dex) == {"classes.dex", "classes2.dex", "classes3.dex", "classes4.dex", COMPANION}
                    and len(libs) == 25, "Expected exact U21 DEX and ARMv7 sets")
            manifest = upgrade_manifest(source.read(MANIFEST))
            refs = set()
            for name in dex.keys() - {COMPANION}:
                refs.update(bridge_references(source.read(name)))
        payload = compile_navigation(java, bt, jar, work, refs)
        verify_library_reorder_arity(bt, work / "dex" / "classes.dex", shared=True)
        require(payload[:4] == b"dex\n" and payload[7] == 0 and
                struct.unpack_from("<I", payload, 32)[0] == len(payload) and
                payload[12:32] == hashlib.sha1(payload[32:]).digest() and
                struct.unpack_from("<I", payload, 8)[0] == zlib.adler32(payload[12:]),
                "Invalid own companion DEX header/signature/checksum")
        print(f"Verified {len(refs)} exact native-to-companion method descriptors", flush=True)
        intermediate, aligned = work / "unaligned.apk", work / "aligned.apk"
        replace_payload(snapshot, intermediate, {COMPANION: payload, MANIFEST: manifest}, dex, libs)
        run_build_tool(bt, "zipalign", "-P", "16", "4", intermediate, aligned)
        run_build_tool(bt, "zipalign", "-c", "-P", "16", "4", aligned)
        with zipfile.ZipFile(snapshot) as source, zipfile.ZipFile(aligned) as result:
            verify_replacement(source, result, payload, manifest)
        before = run_build_tool(bt, "aapt", "dump", "xmltree", snapshot, MANIFEST)
        after = run_build_tool(bt, "aapt", "dump", "xmltree", aligned, MANIFEST)
        old = "    A: android:versionCode(0x0101021b)=(type 0x10)0x657"
        new = old.replace("0x657", hex(VERSION_CODE))
        require(before.splitlines().count(old) == 1 and before.replace(old, new) == after,
                "Decoded manifest must differ only in root android:versionCode")
        # Check shared UID and absence of versionCodeMajor using the previous verifier.
        normalized_old = old.replace("0x657", "0x64e")
        verify_tree(before.replace(old, normalized_old), after.replace(new, normalized_old.replace("0x64e", "0x656")))
        digest = publish_verified(aligned, output)
    print("U22 unsigned APK SHA-256", digest, "unchanged original DEX", len(dex) - 1,
          "ARMv7 libraries", len(libs), flush=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("input", "output", "build-tools", "android-jar"):
        parser.add_argument("--" + name, required=True, type=Path)
    parser.add_argument("--java", default="java")
    a = parser.parse_args()
    advance(a.input.resolve(), a.output.absolute(), a.build_tools.resolve(), a.android_jar.resolve(), a.java)
