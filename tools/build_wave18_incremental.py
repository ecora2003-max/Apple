#!/usr/bin/env python3
"""Advance the exact verified private W17 fixture with three new native stages and own companion."""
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

from build_tv_basis import PROJECT_ZIP_TIMESTAMP
from build_navigation_fixture import (
    APKEDITOR_SHA256, DEX_ENTRY, ROOT,
    bridge_references, check_archive_hash, compile_navigation, native_library,
    payload_hashes, replace_payload, require, run_build_tool, sha256,
    verify_library_category_reorder, verify_library_pin_reorder, verify_library_reorder_arity,
    verify_modal_window_contract,
)

W17_SHA = "f641faeb3bc8e07adc8e27ca10517b38c3d46f69121a183606b59e3067744a19"


def advance(prior, output, editor, bt, jar, java):
    require(prior.is_file() and prior.suffix == ".apk", "Expected private W17 fixture")
    require(output.suffix == ".apk" and not output.exists(), "Choose a new private output")
    require(output.parent.is_dir(), "Output parent must exist")
    with prior.open("rb") as f:
        require(sha256(f) == W17_SHA, "W17 archive hash mismatch")
    check_archive_hash(editor, APKEDITOR_SHA256)
    require(shutil.disk_usage(output.parent).free >= 900 * 1024 ** 2,
            "Insufficient workspace headroom for verified staged APK")
    with tempfile.TemporaryDirectory(prefix="wave18-incremental-", dir=output.parent) as folder:
        work = Path(folder)
        with zipfile.ZipFile(prior) as source:
            require(len(source.namelist()) == len(set(source.namelist())) and source.testzip() is None,
                    "Prior ZIP integrity failed")
            hashes = payload_hashes(source, lambda _: True)
            dex_hashes = payload_hashes(source, DEX_ENTRY.fullmatch)
            libraries = payload_hashes(source, native_library)
            require(len(dex_hashes) == 5 and len(libraries) == 25, "Unexpected W17 ABI or DEX set")
            for file in ("classes.dex", "classes2.dex", "classes3.dex", "classes4.dex"):
                (work / file).write_bytes(source.read(file))
        one, two, three, four = (work / name for name in
                                 ("classes.dex", "classes2.dex", "classes3.dex", "classes4.dex"))

        def patch(name, source, dest):
            subprocess.run([java, "-Xmx2g", "-cp", editor,
                            ROOT / "tools" / (name + ".java"), source, dest], check=True)

        # Imports are intentionally delayed until the pinned preflight passes.
        from verify_compose_artist_responsive_banner import HOOKS, verify as verify_responsive_banner
        from verify_playlist_cover_indicators import verify_playlist_cover_indicators
        from verify_lyrics_share_dialog_boundary import verify_lyrics_share_dialog_boundary
        banner = work / "artist-responsive-banner.dex"
        cover = work / "playlist-cover-indicators.dex"
        patch("PatchComposeArtistResponsiveBanner", two, banner)
        verify_responsive_banner(bt, two, banner, HOOKS)
        patch("PatchPlaylistCoverIndicators", banner, cover)
        verify_playlist_cover_indicators(bt, banner, cover)
        lyrics = work / "lyrics-share-boundary.dex"
        patch("PatchLyricsShareDialogBoundary", cover, lyrics)
        verify_lyrics_share_dialog_boundary(bt, cover, lyrics)
        print("W18 Artist banners, Playlist cover indicators and Lyrics share boundary verified", flush=True)

        verify_library_category_reorder(bt, one, lyrics, four)
        verify_library_pin_reorder(bt, lyrics)
        # Pinned W17 classes3.dex is unchanged; the final complete payload hash check
        # preserves its already verified Atmos method without redundant dexdumps.
        verify_modal_window_contract(bt, one, lyrics, four)

        refs = set()
        for path in (one, lyrics, three, four):
            refs.update(bridge_references(path.read_bytes()))
        replacements = {"classes2.dex": lyrics.read_bytes(),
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
                    result.testzip() is None and payload_hashes(result, lambda _: True) == hashes and
                    result.getinfo("classes5.dex").date_time == PROJECT_ZIP_TIMESTAMP,
                    "W18 APK payload or canonical own-entry metadata mismatch")
        aligned.chmod(0o600)
        os.link(aligned, output)
        with output.open("rb") as f:
            print("W18 unsigned APK SHA-256", sha256(f), "ARMv7 libraries", len(libraries), flush=True)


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
