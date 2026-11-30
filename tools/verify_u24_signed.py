#!/usr/bin/env python3
"""Verify U24 signing identity and unchanged unsigned ZIP payload."""
import argparse
from pathlib import Path

from build_u24_incremental import VERSION_CODE
from verify_baseline import require, sha256
from verify_tv7_upgrade_contract import signed_identity
from verify_u23_signed import verify_signing_payload


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--unsigned", required=True, type=Path)
    parser.add_argument("--signed", required=True, type=Path)
    parser.add_argument("--build-tools", required=True, type=Path)
    args = parser.parse_args()
    require(args.unsigned.resolve() != args.signed.resolve(), "Expected separate unsigned and signed candidates")
    signed_identity(args.build_tools, args.signed, str(VERSION_CODE), "7.0.0")
    count = verify_signing_payload(args.unsigned, args.signed)
    with args.signed.open("rb") as source:
        digest = sha256(source)
    print(f"Verified U24 v3 identity, alignment and {count} unchanged signed ZIP payload entries")
    print(f"Signed APK SHA-256 {digest}; {args.signed.stat().st_size} bytes")


if __name__ == "__main__":
    main()
