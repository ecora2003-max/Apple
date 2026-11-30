#!/usr/bin/env python3
"""Advance the exact verified private W15 unsigned fixture without redoing 50+ unchanged stages."""
import argparse
import hashlib
import os
from pathlib import Path
import shutil
import struct
import subprocess
import tempfile
import zipfile
import zlib

from build_navigation_fixture import (
    APKEDITOR_SHA256, DEX_ENTRY, ROOT, ARTIST_ALT_HOOKS,
    bridge_references, check_archive_hash, compile_navigation, native_library,
    payload_hashes, replace_payload, require, run_build_tool, sha256,
    verify_artist_alt, verify_atmos_preserved, verify_cast_chooser_owner,
    verify_library_category_reorder, verify_library_pin_reorder, verify_library_reorder_arity,
    verify_linked_apps_toolbar_owner, verify_modal_window_contract, verify_playlist_description_owner,
)

W15_SHA = "17244c93c36b208e50e48cefb6bc6f3d6b4ad4ac733464c924d6ea48957e3160"


def advance(prior, output, editor, bt, jar, java):
    require(prior.is_file() and prior.suffix == ".apk", "Expected private W15 fixture")
    require(output.suffix == ".apk" and not output.exists(), "Choose a new private output")
    require(output.parent.is_dir(), "Output parent must exist")
    with prior.open("rb") as f:
        require(sha256(f) == W15_SHA, "W15 archive hash mismatch")
    check_archive_hash(editor, APKEDITOR_SHA256)
    require(shutil.disk_usage(output.parent).free >= 850 * 1024 ** 2,
            "Insufficient workspace headroom for verified staged APK")
    with tempfile.TemporaryDirectory(prefix="wave16-incremental-", dir=output.parent) as folder:
        work = Path(folder)
        with zipfile.ZipFile(prior) as source:
            require(len(source.namelist()) == len(set(source.namelist())) and source.testzip() is None,
                    "Prior ZIP integrity failed")
            hashes = payload_hashes(source, lambda _: True)
            dex_hashes = payload_hashes(source, DEX_ENTRY.fullmatch)
            libraries = payload_hashes(source, native_library)
            require(len(dex_hashes) == 5 and len(libraries) == 25, "Unexpected W15 ABI or DEX set")
            for file in ("classes.dex", "classes2.dex", "classes3.dex", "classes4.dex"):
                (work / file).write_bytes(source.read(file))
        one, two, three, four = (work / name for name in
                                 ("classes.dex", "classes2.dex", "classes3.dex", "classes4.dex"))

        def patch(name, source, dest):
            subprocess.run([java, "-Xmx2g", "-cp", editor,
                            ROOT / "tools" / (name + ".java"), source, dest], check=True)

        alt, cast, desc, toolbar = (work / name for name in
                                    ("artist-alt.dex", "cast-chooser.dex", "description.dex", "toolbar.dex"))
        patch("PatchComposeArtistAlternateHeader", two, alt)
        verify_artist_alt(bt, two, alt, ARTIST_ALT_HOOKS)
        print("W16 native alternate Artist header verified", flush=True)
        patch("PatchCastChooserOwner", alt, cast)
        verify_cast_chooser_owner(bt, alt, cast)
        print("W16 native Cast chooser verified", flush=True)
        patch("PatchPlaylistDescriptionOwner", cast, desc)
        verify_playlist_description_owner(bt, cast, desc)
        print("W16 native Playlist description verified", flush=True)
        patch("PatchLinkedAppsToolbarOwner", three, toolbar)
        verify_linked_apps_toolbar_owner(bt, three, toolbar)
        print("W16 native Linked Apps toolbar verified", flush=True)

        verify_library_category_reorder(bt, one, desc, four)
        verify_library_pin_reorder(bt, desc)
        verify_atmos_preserved(bt, three, toolbar)
        verify_modal_window_contract(bt, one, desc, four)

        refs = set()
        for path in (one, desc, toolbar, four):
            refs.update(bridge_references(path.read_bytes()))
        replacements = {"classes2.dex": desc.read_bytes(), "classes3.dex": toolbar.read_bytes(),
                        "classes5.dex": compile_navigation(java, bt, jar, work, refs)}
        verify_library_reorder_arity(bt, work / "dex" / "classes.dex", shared=True)
        print(f"Verified {len(refs)} exact native-to-companion method descriptors", flush=True)
        for name, payload in replacements.items():
            require(payload[:4] == b"dex\n" and payload[7] == 0 and
                    struct.unpack_from("<I", payload, 32)[0] == len(payload) and
                    payload[12:32] == hashlib.sha1(payload[32:]).digest() and
                    struct.unpack_from("<I", payload, 8)[0] == zlib.adler32(payload[12:]),
                    f"Invalid DEX header/signature/checksum: {name}")
            hashes[name] = hashlib.sha256(payload).hexdigest()
        unaligned, aligned = work / "unaligned.apk", work / "aligned.apk"
        replace_payload(prior, unaligned, replacements, dex_hashes, libraries)
        run_build_tool(bt, "zipalign", "-P", "16", "4", unaligned, aligned)
        run_build_tool(bt, "zipalign", "-c", "-P", "16", "4", aligned)
        with zipfile.ZipFile(aligned) as result:
            require(len(result.namelist()) == len(set(result.namelist())) and
                    result.testzip() is None and payload_hashes(result, lambda _: True) == hashes,
                    "W16 APK payload mismatch")
        aligned.chmod(0o600)
        os.link(aligned, output)
        with output.open("rb") as f:
            print("W16 unsigned APK SHA-256", sha256(f), "ARMv7 libraries", len(libraries), flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("input", "output", "apkeditor", "build-tools", "android-jar"):
        parser.add_argument("--" + name, required=True, type=Path)
    parser.add_argument("--java", default="java")
    a = parser.parse_args()
    advance(a.input.resolve(), a.output.absolute(), a.apkeditor.resolve(),
            a.build_tools.resolve(), a.android_jar.resolve(), a.java)


if __name__ == "__main__":
    main()
