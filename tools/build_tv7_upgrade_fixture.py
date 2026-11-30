#!/usr/bin/env python3
"""Build a separate unsigned emulator-only upgrade fixture from pinned W19, never a release."""
import argparse
import os
from pathlib import Path
import shutil
import tempfile
import zipfile

from build_tv_basis import DEX_ENTRY, native_library, payload_hashes, replace_payload
from verify_baseline import require, run_build_tool, sha256
from verify_tv7_upgrade_contract import (
    MANIFEST, proposed_manifest, verify, verify_candidate_payload, verify_tree,
)


def publish_verified(aligned, output):
    # Hash the verified private inode before publishing the new hard link.
    with aligned.open("rb") as stream:
        digest = sha256(stream)
    aligned.chmod(0o600)
    os.link(aligned, output)
    return digest


def build(build_tools, tv7, unsigned, signed, output):
    require(output.suffix == ".apk" and not output.exists() and output.parent.is_dir(),
            "Choose a new private output APK")
    require(shutil.disk_usage(output.parent).free >= 500 * 1024 ** 2,
            "Insufficient private workspace for two staged APKs")
    verify(build_tools, tv7, unsigned, signed)
    with tempfile.TemporaryDirectory(prefix="tv7-upgrade-", dir=output.parent) as folder:
        work = Path(folder)
        intermediate = work / "unaligned.apk"
        aligned = work / "aligned.apk"
        with zipfile.ZipFile(unsigned) as source:
            manifest = proposed_manifest(source.read(MANIFEST))
            dex_hashes = payload_hashes(source, DEX_ENTRY.fullmatch)
            libs = payload_hashes(source, native_library)
        replace_payload(unsigned, intermediate, {MANIFEST: manifest}, dex_hashes, libs)
        run_build_tool(build_tools, "zipalign", "-P", "16", "4", intermediate, aligned)
        run_build_tool(build_tools, "zipalign", "-c", "-P", "16", "4", aligned)
        with zipfile.ZipFile(unsigned) as source, zipfile.ZipFile(aligned) as candidate:
            require(candidate.testzip() is None, "Invalid candidate ZIP")
            verify_candidate_payload(source, candidate, manifest)
        verify_tree(run_build_tool(build_tools, "aapt", "dump", "xmltree", unsigned, MANIFEST),
                    run_build_tool(build_tools, "aapt", "dump", "xmltree", aligned, MANIFEST))
        digest = publish_verified(aligned, output)
    print("Unsigned emulator-only upgrade fixture SHA-256", digest, flush=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--build-tools", required=True, type=Path)
    parser.add_argument("--tv7", required=True, type=Path)
    parser.add_argument("--w19-unsigned", required=True, type=Path)
    parser.add_argument("--w19-signed", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path)
    args = parser.parse_args()
    build(args.build_tools.resolve(), args.tv7.resolve(), args.w19_unsigned.resolve(),
          args.w19_signed.resolve(), args.output.absolute())
