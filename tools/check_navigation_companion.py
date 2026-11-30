#!/usr/bin/env python3
"""Compile only our navigation companion; no source APK or private fixture required."""
import argparse
import hashlib
from pathlib import Path
import tempfile

from build_navigation_fixture import compile_navigation
from verify_library_reorder_arity import verify_library_reorder_arity


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--build-tools", type=Path, required=True)
    parser.add_argument("--android-jar", type=Path, required=True)
    parser.add_argument("--java", default="java")
    args = parser.parse_args()
    if not args.android_jar.is_file() or not args.build_tools.is_dir():
        parser.error("SDK platform JAR and build tools must exist")
    with tempfile.TemporaryDirectory(prefix="navigation-companion-") as name:
        work = Path(name)
        payload = compile_navigation(args.java, args.build_tools.resolve(),
                                     args.android_jar.resolve(), work)
        verify_library_reorder_arity(args.build_tools.resolve(),
                                     work / "dex" / "classes.dex", shared=True)
        print("Own navigation SDK/D8 and compiled reflection contract: PASS")
        print(f"Companion SHA-256: {hashlib.sha256(payload).hexdigest()}")
        print("No APK loaded, no native-to-companion ABI verification, no device test.")


if __name__ == "__main__":
    main()
