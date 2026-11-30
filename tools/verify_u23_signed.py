#!/usr/bin/env python3
"""Verify that signing the already validated U23 candidate changes no ZIP payload."""
import argparse
from pathlib import Path
import zipfile

from build_tv_basis import is_signature_metadata, payload_hashes
from verify_baseline import require, sha256
from verify_tv7_upgrade_contract import signed_identity


def verify_signing_payload(unsigned, signed):
    with zipfile.ZipFile(unsigned) as before, zipfile.ZipFile(signed) as after:
        names = before.namelist()
        require(len(names) == len(set(names)) and names == after.namelist()
                and not any(is_signature_metadata(name) for name in names),
                "Unexpected ZIP entries or v1 signature metadata")
        require(before.testzip() is None and after.testzip() is None,
                "ZIP payload integrity failure")
        require(payload_hashes(before, lambda _: True) == payload_hashes(after, lambda _: True),
                "Signing modified an already verified payload entry")
        metadata = lambda z: [(n.filename, n.compress_type, n.date_time, n.file_size, n.CRC)
                              for n in z.infolist()]
        require(metadata(before) == metadata(after), "Signing modified ZIP metadata")
    return len(names)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--unsigned", required=True, type=Path)
    parser.add_argument("--signed", required=True, type=Path)
    parser.add_argument("--build-tools", required=True, type=Path)
    args = parser.parse_args()
    require(args.unsigned.resolve() != args.signed.resolve(), "Expected separate unsigned and signed candidates")
    signed_identity(args.build_tools, args.signed, "1625", "7.0.0")
    count = verify_signing_payload(args.unsigned, args.signed)
    with args.signed.open("rb") as source:
        digest = sha256(source)
    print(f"Verified U23 v3 identity, alignment and {count} unchanged signed ZIP payload entries")
    print(f"Signed APK SHA-256 {digest}; {args.signed.stat().st_size} bytes")


if __name__ == "__main__":
    main()
