#!/usr/bin/env python3
"""Build the unsigned U24 candidate from the exact privately supplied signed U23."""
import argparse
import hashlib
from pathlib import Path
import shutil
import struct
import tempfile
import zipfile

from build_navigation_fixture import (bridge_references, compile_navigation, verify_atmos_preserved,
                                      verify_library_reorder_arity)
from build_tv7_upgrade_fixture import publish_verified
from build_tv_basis import (APKEDITOR_SHA256, COMPANION_DEX, MAIN_ACTIVITY_DEX, PROJECT_ZIP_TIMESTAMP, is_signature_metadata,
                            native_library, payload_hashes, replace_payload)
from build_u23_incremental import apply_stages, check_dex, VERSION_OFFSET
from verify_baseline import DEX_ENTRY, check_archive_hash, require, run_build_tool
from verify_tv7_upgrade_contract import MANIFEST, SHARED_UID, signed_identity

U23_SHA = "d7079eb9acbf2bc632c2d8198f37ad0b2937ed1aa500f6c9cbe0b37755c258bb"
U23_MANIFEST = "0e9dcd79a2bbff98474c8310deabb8f882b0baad72034f3c64d3496d4ab6156a"
U24_MANIFEST = "db6e453876c8a0b109ddb926848b642d6358a9a8eee353067865f0aa2d5a8740"
U23_DEX = {
    "classes.dex": "b144e9ff2d1ad7144ddf5db1b602a4b902d6800d8675497c59b3217d68106604",
    "classes2.dex": "6c8ae79b258e782374bde9d54e679baa60eb5552d16d49c750b54714606fd2c1",
    "classes3.dex": "41b0dc9cb57817e6e3f13b6277453bbcf5f353aeb50e7295aaa054f539989522",
    "classes4.dex": "e2c76d1c377ec9b58689e36516d0c30b3fe52f5fa2756f30f97f0e9824a6b42a",
    COMPANION_DEX: "903e674c9b9c4fbd2d60eceb1a2366365c9a0b88de33caa373d1ab77654b2632",
}
PREVIOUS_CODE = 1625
VERSION_CODE = 1626
CHANGED_NATIVE = {"classes.dex", MAIN_ACTIVITY_DEX, "classes3.dex"}
CHANGED_ENTRIES = {MANIFEST, COMPANION_DEX, *CHANGED_NATIVE}


def upgrade_manifest(original):
    require(hashlib.sha256(original).hexdigest() == U23_MANIFEST, "Unexpected U23 manifest")
    require(struct.unpack_from("<II", original, VERSION_OFFSET - 4) == (0x10000008, PREVIOUS_CODE),
            "Unexpected U23 typed version field")
    changed = bytearray(original)
    struct.pack_into("<I", changed, VERSION_OFFSET, VERSION_CODE)
    require(hashlib.sha256(changed).hexdigest() == U24_MANIFEST, "Unexpected U24 manifest")
    return bytes(changed)


def verify_version_tree(before, after):
    attribute = "    A: android:versionCode(0x0101021b)=(type 0x10)"
    old, new = attribute + hex(PREVIOUS_CODE), attribute + hex(VERSION_CODE)
    require(before.splitlines().count(old) == 1 and before.splitlines().count(SHARED_UID) == 1
            and "versionCodeMajor" not in before and before.replace(old, new) == after,
            "Decoded manifest must differ only in root android:versionCode")


def verify_replacement(source, result, replacements):
    require(replacements.keys() == CHANGED_ENTRIES, "Unexpected U24 replacement set")
    names = source.namelist()
    require(len(names) == len(set(names)) and names == result.namelist() and result.testzip() is None,
            "Rebuilt ZIP integrity, entry set or order changed")
    require(not any(is_signature_metadata(name) for name in names), "Unexpected source signature metadata")
    original = payload_hashes(source, lambda _: True)
    expected = original.copy()
    expected.update({name: hashlib.sha256(data).hexdigest() for name, data in replacements.items()})
    require(all(original[name] != expected[name] for name in replacements), "Missing planned U24 change")
    require(payload_hashes(result, lambda _: True) == expected, "Unexpected U24 payload change")
    for entry in source.infolist():
        destination = result.getinfo(entry.filename)
        stamp = PROJECT_ZIP_TIMESTAMP if entry.filename == COMPANION_DEX else entry.date_time
        require((destination.compress_type, destination.date_time) == (entry.compress_type, stamp),
                "Unexpected ZIP metadata change: " + entry.filename)


def native_stages():
    from verify_lyrics_controls_autohide import verify as lyrics
    from verify_compose_media_draw_order import verify as media
    from verify_library_focus_scroll import verify as libfocus
    from verify_radio_station_media import verify as radio
    return {
        "classes.dex": (("PatchComposeMediaDrawOrder", media), ("PatchLibraryFocusScroll", libfocus)),
        MAIN_ACTIVITY_DEX: (("PatchLyricsControlsAutohide", lyrics),),
        "classes3.dex": (("PatchRadioStationMedia", radio),),
    }


def advance(prior, output, editor, bt, jar, java):
    require(prior.is_file() and prior.suffix == ".apk", "Expected private U23 input APK")
    require(output.suffix == ".apk" and not output.exists() and output.parent.is_dir(),
            "Choose a new private output APK")
    require(shutil.disk_usage(output.parent).free >= 600 * 1024 ** 2, "Insufficient private build space")
    with tempfile.TemporaryDirectory(prefix="u24-incremental-", dir=output.parent) as folder:
        work = Path(folder)
        snapshot = work / "verified-u23.apk"
        shutil.copyfile(prior, snapshot)
        snapshot.chmod(0o400)
        check_archive_hash(snapshot, U23_SHA)
        signed_identity(bt, snapshot, str(PREVIOUS_CODE), "7.0.0")
        check_archive_hash(editor, APKEDITOR_SHA256)
        with zipfile.ZipFile(snapshot) as source:
            names = source.namelist()
            require(len(names) == len(set(names)) and source.testzip() is None, "Invalid pinned U23 ZIP")
            dex = payload_hashes(source, DEX_ENTRY.fullmatch)
            require(dex == U23_DEX, "Unexpected U23 DEX set or preimage")
            libs = payload_hashes(source, native_library)
            require(len(libs) == 25 and all(n.startswith("lib/armeabi-v7a/") for n in libs),
                    "Unexpected U23 native library set")
            replacements = {MANIFEST: upgrade_manifest(source.read(MANIFEST))}
            refs = set()
            for name in dex.keys() - {COMPANION_DEX}:
                if name in CHANGED_NATIVE:
                    (work / name).write_bytes(source.read(name))
                else:
                    refs.update(bridge_references(source.read(name)))
        stages = native_stages()
        require(stages.keys() == CHANGED_NATIVE, "Missing or unexpected U24 native pipeline")
        for name, sequence in stages.items():
            original = work / name
            patched = apply_stages(original, work, bt, editor, java, sequence)
            if name == "classes3.dex":
                verify_atmos_preserved(bt, original, patched)
            replacements[name] = patched.read_bytes()
            refs.update(bridge_references(replacements[name]))
        companion = compile_navigation(java, bt, jar, work, refs)
        check_dex(companion, COMPANION_DEX)
        verify_library_reorder_arity(bt, work / "dex" / "classes.dex", shared=True)
        replacements[COMPANION_DEX] = companion
        intermediate, aligned = work / "unaligned.apk", work / "aligned.apk"
        replace_payload(snapshot, intermediate, replacements, dex, libs)
        run_build_tool(bt, "zipalign", "-P", "16", "4", intermediate, aligned)
        run_build_tool(bt, "zipalign", "-c", "-P", "16", "4", aligned)
        with zipfile.ZipFile(snapshot) as source, zipfile.ZipFile(aligned) as candidate:
            verify_replacement(source, candidate, replacements)
        verify_version_tree(run_build_tool(bt, "aapt", "dump", "xmltree", snapshot, MANIFEST),
                            run_build_tool(bt, "aapt", "dump", "xmltree", aligned, MANIFEST))
        digest = publish_verified(aligned, output)
    print(f"U24 unsigned APK SHA-256 {digest}; {len(refs)} verified native bridge descriptors; "
          f"{len(libs)} unchanged ARMv7 libraries", flush=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("input", "output", "apkeditor", "build-tools", "android-jar"):
        parser.add_argument("--" + name, required=True, type=Path)
    parser.add_argument("--java", default="java")
    args = parser.parse_args()
    advance(args.input.resolve(), args.output.absolute(), args.apkeditor.resolve(), args.build_tools.resolve(),
            args.android_jar.resolve(), args.java)
