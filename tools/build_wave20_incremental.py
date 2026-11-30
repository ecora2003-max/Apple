#!/usr/bin/env python3
"""Rebuild only the project's own navigation DEX from the exact private W19 fixture."""
import argparse
import hashlib
import os
from pathlib import Path
import shutil
import struct
import tempfile
import zipfile
import zlib

from build_tv_basis import PROJECT_ZIP_TIMESTAMP
from build_navigation_fixture import (
    DEX_ENTRY, bridge_references, compile_navigation, native_library, payload_hashes,
    replace_payload, require, run_build_tool, sha256, verify_library_reorder_arity,
)
from build_tv7_upgrade_fixture import publish_verified

W19_SHA = "2af2a06b33810fe6060376586c50447a67e59bf55062ad788312e5043d8fdd76"
COMPANION = "classes5.dex"


def verify_replacement(source, result, new_companion):
    require(len(result.namelist()) == len(set(result.namelist())) and result.testzip() is None,
            "Invalid rebuilt APK ZIP")
    expected = payload_hashes(source, lambda _: True)
    expected[COMPANION] = hashlib.sha256(new_companion).hexdigest()
    require(payload_hashes(result, lambda _: True) == expected, "Non-companion APK payload changed")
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
        require(sha256(stream) == W19_SHA, "W19 archive hash mismatch")
    snapshot.chmod(0o400)


def advance(prior, output, bt, jar, java):
    require(prior.is_file() and prior.suffix == ".apk", "Expected private W19 fixture")
    require(output.suffix == ".apk" and not output.exists() and output.parent.is_dir(),
            "Choose a new private output APK")
    require(shutil.disk_usage(output.parent).free >= 700 * 1024 ** 2,
            "Insufficient private workspace for verified companion replacement")
    with tempfile.TemporaryDirectory(prefix="wave20-incremental-", dir=output.parent) as folder:
        work = Path(folder)
        snapshot = work / "verified-w19.apk"
        snapshot_input(prior, snapshot)
        with zipfile.ZipFile(snapshot) as source:
            require(len(source.namelist()) == len(set(source.namelist())) and source.testzip() is None,
                    "Pinned W19 ZIP integrity failed")
            dex = payload_hashes(source, DEX_ENTRY.fullmatch)
            libs = payload_hashes(source, native_library)
            require(set(dex) == {"classes.dex", "classes2.dex", "classes3.dex", "classes4.dex", COMPANION}
                    and len(libs) == 25, "Expected exact W19 DEX and ARMv7 sets")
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
        replace_payload(snapshot, intermediate, {COMPANION: payload}, dex, libs)
        run_build_tool(bt, "zipalign", "-P", "16", "4", intermediate, aligned)
        run_build_tool(bt, "zipalign", "-c", "-P", "16", "4", aligned)
        with zipfile.ZipFile(snapshot) as source, zipfile.ZipFile(aligned) as result:
            verify_replacement(source, result, payload)
        digest = publish_verified(aligned, output)
    print("W20 unsigned APK SHA-256", digest, "unchanged original DEX", len(dex) - 1,
          "ARMv7 libraries", len(libs), flush=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("input", "output", "build-tools", "android-jar"):
        parser.add_argument("--" + name, required=True, type=Path)
    parser.add_argument("--java", default="java")
    a = parser.parse_args()
    advance(a.input.resolve(), a.output.absolute(), a.build_tools.resolve(), a.android_jar.resolve(), a.java)
