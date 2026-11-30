#!/usr/bin/env python3
"""Build an unsigned U23 upgrade candidate from the pinned, privately supplied signed U22."""
import argparse
import hashlib
from pathlib import Path
import shutil
import struct
import subprocess
import tempfile
import zipfile
import zlib

from build_navigation_fixture import (ROOT, bridge_references, compile_navigation, verify_atmos_preserved,
                                      verify_library_reorder_arity)
from build_tv7_upgrade_fixture import publish_verified
from build_tv_basis import (APKEDITOR_SHA256, COMPANION_DEX, MAIN_ACTIVITY_DEX, PROJECT_ZIP_TIMESTAMP,
                            is_signature_metadata, native_library, payload_hashes, replace_payload)
from verify_baseline import DEX_ENTRY, check_archive_hash, require, run_build_tool, sha256
from verify_tv7_upgrade_contract import MANIFEST, SHARED_UID, signed_identity

U22_SHA = "883cf19a5a4178205fbbfd68b30d59a79aea5da0d1069023fd3429c05b2124ea"
U22_MANIFEST = "7ce50af8b565dae44d4201f244db66b4dcebe157bb12dcb22b5b06753172d5ce"
U22_NATIVE = {
    "classes.dex": "de8811fb0ebb596783fd21bc1b3e4db5208b3d8219d3b2934a93180770681bb1",
    MAIN_ACTIVITY_DEX: "8055a419b742cd33a2a6e38621f4f4a114afacc3cb0cc8e40bc38b9f4e98604e",
    "classes3.dex": "a23707ae6b2bbb25399bf911c69e4a26510ca49d7ff7e2b42e1a8629667b718e",
}
PREVIOUS_CODE = 1624
VERSION_CODE = 1625
CHANGED_ENTRIES = {MANIFEST, COMPANION_DEX, *U22_NATIVE}
VERSION_OFFSET = 0x6a0c


def upgrade_manifest(original):
    require(hashlib.sha256(original).hexdigest() == U22_MANIFEST, "Unexpected U22 manifest")
    require(struct.unpack_from("<II", original, VERSION_OFFSET - 4) == (0x10000008, PREVIOUS_CODE),
            "Unexpected U22 typed version field")
    changed = bytearray(original)
    struct.pack_into("<I", changed, VERSION_OFFSET, VERSION_CODE)
    return bytes(changed)


def verify_version_tree(before, after):
    attribute = "    A: android:versionCode(0x0101021b)=(type 0x10)"
    old, new = attribute + hex(PREVIOUS_CODE), attribute + hex(VERSION_CODE)
    require(before.splitlines().count(old) == 1 and before.splitlines().count(SHARED_UID) == 1
            and "versionCodeMajor" not in before and before.replace(old, new) == after,
            "Decoded manifest must differ only in root android:versionCode")


def check_dex(payload, name):
    require(len(payload) >= 112 and payload[:4] == b"dex\n" and payload[7] == 0
            and struct.unpack_from("<I", payload, 32)[0] == len(payload)
            and payload[12:32] == hashlib.sha1(payload[32:]).digest()
            and struct.unpack_from("<I", payload, 8)[0] == zlib.adler32(payload[12:]),
            f"Invalid DEX header, size or checksum: {name}")


def native_stages():
    # Import only after preflight. Each stage owns and verifies its specific original methods.
    from verify_album_footer_focus import verify_album_footer_focus
    from verify_library_media_focus import verify_library_media_focus
    from verify_library_refresh_top_action import verify_library_refresh_top_action
    from verify_top_tab_container_color import verify_top_tab_container_color
    from verify_top_tab_surface_bounds import verify_top_tab_surface_bounds
    from verify_toolbar_menu_entry import verify as verify_toolbar_menu_entry
    from verify_top_side_surface_placement import verify_top_side_surface_placement
    return {
        # The menu renderer requires the exact pristine U22 DEX as its input.
        "classes.dex": (("PatchToolbarMenuEntry", verify_toolbar_menu_entry),
                        ("PatchTopTabSurfaceBounds", verify_top_tab_surface_bounds)),
        MAIN_ACTIVITY_DEX: (("PatchLibraryMediaFocus", verify_library_media_focus),
                            ("PatchLibraryRefreshTopAction", verify_library_refresh_top_action),
                            ("PatchTopTabContainerColor", verify_top_tab_container_color),
                            ("PatchAlbumFooterFocus", verify_album_footer_focus)),
        "classes3.dex": (("PatchTopSideSurfacePlacement", verify_top_side_surface_placement),),
    }


def apply_stages(original, work, bt, editor, java, stages):
    before = original
    for patcher, verify in stages:
        after = work / (patcher + ".dex")
        with before.open("rb") as stream:
            before_digest = sha256(stream)
        before.chmod(0o400)
        subprocess.run([java, "-Xmx2g", "-cp", editor, ROOT / "tools" / (patcher + ".java"),
                        before, after], check=True)
        check_archive_hash(before, before_digest)
        payload = after.read_bytes()
        check_dex(payload, patcher)
        after_digest = hashlib.sha256(payload).hexdigest()
        require(after_digest != before_digest, f"Native patch made no change: {patcher}")
        after.chmod(0o400)
        verify(bt, before, after)
        check_archive_hash(after, after_digest)
        before = after
    require(before != original, "No native U23 stages configured")
    return before


def verify_replacement(source, result, replacements):
    require(replacements.keys() == CHANGED_ENTRIES, "Unexpected U23 replacement set")
    names = source.namelist()
    require(len(names) == len(set(names)) and names == result.namelist() and result.testzip() is None,
            "Rebuilt ZIP integrity, entry set or order changed")
    require(not any(is_signature_metadata(name) for name in names), "Unexpected source signature metadata")
    original = payload_hashes(source, lambda _: True)
    expected = original.copy()
    expected.update({name: hashlib.sha256(data).hexdigest() for name, data in replacements.items()})
    require(all(original[name] != expected[name] for name in replacements), "Missing planned U23 change")
    require(payload_hashes(result, lambda _: True) == expected, "Unexpected U23 payload change")
    for entry in source.infolist():
        destination = result.getinfo(entry.filename)
        stamp = PROJECT_ZIP_TIMESTAMP if entry.filename == COMPANION_DEX else entry.date_time
        require((destination.compress_type, destination.date_time) == (entry.compress_type, stamp),
                "Unexpected ZIP metadata change: " + entry.filename)


def advance(prior, output, editor, bt, jar, java):
    require(prior.is_file() and prior.suffix == ".apk", "Expected private U22 input APK")
    require(output.suffix == ".apk" and not output.exists() and output.parent.is_dir(),
            "Choose a new private output APK")
    require(shutil.disk_usage(output.parent).free >= 900 * 1024 ** 2, "Insufficient private build space")
    with tempfile.TemporaryDirectory(prefix="u23-incremental-", dir=output.parent) as folder:
        work = Path(folder)
        snapshot = work / "verified-u22.apk"
        shutil.copyfile(prior, snapshot)
        snapshot.chmod(0o400)
        check_archive_hash(snapshot, U22_SHA)
        signed_identity(bt, snapshot, str(PREVIOUS_CODE), "7.0.0")
        check_archive_hash(editor, APKEDITOR_SHA256)
        with zipfile.ZipFile(snapshot) as source:
            names = source.namelist()
            require(len(names) == len(set(names)) and source.testzip() is None,
                    "Invalid pinned U22 ZIP")
            dex = payload_hashes(source, DEX_ENTRY.fullmatch)
            require(dex.keys() == {"classes4.dex", COMPANION_DEX, *U22_NATIVE}
                    and all(dex[name] == digest for name, digest in U22_NATIVE.items()),
                    "Unexpected U22 DEX set or native preimage")
            libs = payload_hashes(source, native_library)
            require(len(libs) == 25 and all(n.startswith("lib/armeabi-v7a/") for n in libs),
                    "Unexpected U22 native library set")
            replacements = {MANIFEST: upgrade_manifest(source.read(MANIFEST))}
            refs = set(bridge_references(source.read("classes4.dex")))
            for name in U22_NATIVE:
                (work / name).write_bytes(source.read(name))
        stages = native_stages()
        require(stages.keys() == U22_NATIVE.keys(), "Missing or unexpected U23 native DEX pipeline")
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
    print(f"U23 unsigned APK SHA-256 {digest}; {len(refs)} verified native bridge descriptors; "
          f"{len(libs)} unchanged ARMv7 libraries", flush=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("input", "output", "apkeditor", "build-tools", "android-jar"):
        parser.add_argument("--" + name, required=True, type=Path)
    parser.add_argument("--java", default="java")
    args = parser.parse_args()
    advance(args.input.resolve(), args.output.absolute(), args.apkeditor.resolve(),
            args.build_tools.resolve(), args.android_jar.resolve(), args.java)
