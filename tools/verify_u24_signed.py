#!/usr/bin/env python3
"""Verify U24 signing identity and unchanged unsigned ZIP payload."""
import argparse
import re
from pathlib import Path

from build_u24_incremental import VERSION_CODE
from verify_baseline import check_archive_hash, require, sha256
from verify_tv7_upgrade_contract import signed_identity
from verify_u23_signed import verify_signing_payload


def verify_candidate(unsigned, signed, build_tools, unsigned_sha256):
    require(unsigned.resolve() != signed.resolve(), "Expected separate unsigned and signed candidates")
    require(re.fullmatch(r"[0-9a-f]{64}", unsigned_sha256) is not None, "Expected exact freeze digest")
    check_archive_hash(unsigned, unsigned_sha256)
    signed_identity(build_tools, signed, str(VERSION_CODE), "7.0.0")
    count = verify_signing_payload(unsigned, signed)
    check_archive_hash(unsigned, unsigned_sha256)
    with signed.open("rb") as source:
        digest = sha256(source)
    return count, digest, signed.stat().st_size


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--unsigned", required=True, type=Path)
    parser.add_argument("--signed", required=True, type=Path)
    parser.add_argument("--unsigned-sha256", required=True)
    parser.add_argument("--build-tools", required=True, type=Path)
    args = parser.parse_args()
    count, digest, size = verify_candidate(args.unsigned, args.signed, args.build_tools, args.unsigned_sha256)
    print(f"Verified U24 v3 identity, alignment and {count} unchanged signed ZIP payload entries")
    print(f"Signed APK SHA-256 {digest}; {size} bytes")


if __name__ == "__main__":
    main()
