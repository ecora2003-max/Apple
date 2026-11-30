"""Synthetic checks; no private APK required."""
import hashlib
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
import zipfile

import build_u21_incremental as build


class U21Test(unittest.TestCase):
    def test_version_only(self):
        import struct
        original = bytearray(0x6a10)
        struct.pack_into("<II", original, 0x6a08, 0x10000008, 1614)
        with patch.object(build, "proposed_manifest") as verify:
            result = build.upgrade_manifest(bytes(original))
            verify.assert_called_once_with(bytes(original))
        self.assertEqual(result[:0x6a0c], original[:0x6a0c])
        self.assertEqual(struct.unpack_from("<I", result, 0x6a0c)[0], 1623)
        self.assertGreater(build.VERSION_CODE, 1622)

    def test_reject_unverified_input(self):
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder)
            prior, output = root / "input.apk", root / "output.apk"
            prior.write_bytes(b"wrong")
            with self.assertRaisesRegex(ValueError, "W20 archive hash mismatch"):
                build.advance(prior, output, root, root, "unused")
            self.assertFalse(output.exists())

    def test_exact_replacement(self):
        from io import BytesIO
        def archive(dex, manifest, other=b"retain"):
            buf = BytesIO()
            with zipfile.ZipFile(buf, "w") as z:
                for name, data in ((build.COMPANION, dex), (build.MANIFEST, manifest), ("classes.dex", other)):
                    z.writestr(zipfile.ZipInfo(name, build.PROJECT_ZIP_TIMESTAMP), data)
            return zipfile.ZipFile(buf)
        with archive(b"old", b"old") as before, archive(b"new", b"version") as after:
            build.verify_replacement(before, after, b"new", b"version")
        with archive(b"old", b"old") as before, archive(b"new", b"version", b"changed") as after:
            with self.assertRaises(ValueError):
                build.verify_replacement(before, after, b"new", b"version")


if __name__ == "__main__":
    unittest.main()
