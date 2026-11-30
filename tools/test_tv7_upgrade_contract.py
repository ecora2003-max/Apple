#!/usr/bin/env python3
"""Synthetic counterexamples for the static upgrade candidate's two narrow allowances."""
from io import BytesIO
import unittest
import zipfile

from verify_tv7_upgrade_contract import MANIFEST, SHARED_UID, verify_candidate_payload, verify_tree


class UpgradeContractTest(unittest.TestCase):
    def test_manifest_scope(self):
        line = "    A: android:versionCode(0x0101021b)=(type 0x10)"
        before = SHARED_UID + "\n" + line + "0x64e"
        after = before.replace("0x64e", "0x656")
        verify_tree(before, after)
        for invalid in (before, after.replace("com.apple.android", "other"), after + "\nextra"):
            with self.assertRaises(ValueError):
                verify_tree(before, invalid)

    def archive(self, manifest, resources=b"retained", compression=zipfile.ZIP_STORED, signature=False):
        data = BytesIO()
        with zipfile.ZipFile(data, "w") as archive:
            archive.writestr(MANIFEST, manifest, compress_type=zipfile.ZIP_DEFLATED)
            archive.writestr("resources.arsc", resources, compress_type=compression)
            if signature:
                archive.writestr("META-INF/EMULATOR.SF", b"synthetic")
        result = zipfile.ZipFile(data)
        self.addCleanup(result.close)
        return result

    def test_payload_and_storage(self):
        source = self.archive(b"old")
        verify_candidate_payload(source, self.archive(b"new", signature=True), b"new")
        for invalid in (source, self.archive(b"new", b"changed"),
                        self.archive(b"new", compression=zipfile.ZIP_DEFLATED)):
            with self.assertRaises(ValueError):
                verify_candidate_payload(source, invalid, b"new")


if __name__ == "__main__":
    unittest.main()
