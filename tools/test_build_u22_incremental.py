"""Synthetic checks; no private APK required."""
import hashlib
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
import zipfile

import build_u22_incremental as build


class U22Test(unittest.TestCase):
    def test_version_only(self):
        import struct
        original = bytearray(0x6a10)
        struct.pack_into("<II", original, 0x6a08, 0x10000008, 1623)
        with patch.object(build, "U21_MANIFEST", hashlib.sha256(original).hexdigest()), \
                patch.object(build, "proposed_manifest") as verify:
            result = build.upgrade_manifest(bytes(original))
            normalized = bytearray(original)
            struct.pack_into("<I", normalized, 0x6a0c, 1614)
            verify.assert_called_once_with(bytes(normalized))
        self.assertEqual(result[:0x6a0c], original[:0x6a0c])
        self.assertEqual(struct.unpack_from("<I", result, 0x6a0c)[0], 1624)
        self.assertGreater(build.VERSION_CODE, 1623)

    def test_reject_wrong_manifest_hash_and_type(self):
        import struct
        original = bytearray(0x6a10)
        struct.pack_into("<II", original, 0x6a08, 0x10000003, 1623)
        with self.assertRaisesRegex(ValueError, "Unexpected U21 manifest"):
            build.upgrade_manifest(bytes(original))
        with patch.object(build, "U21_MANIFEST", hashlib.sha256(original).hexdigest()):
            with self.assertRaisesRegex(ValueError, "Unexpected U21 typed version field"):
                build.upgrade_manifest(bytes(original))

    def test_reject_unverified_input(self):
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder)
            prior, output = root / "input.apk", root / "output.apk"
            prior.write_bytes(b"wrong")
            with self.assertRaisesRegex(ValueError, "U21 archive hash mismatch"):
                build.advance(prior, output, root, root, "unused")
            self.assertFalse(output.exists())

    def test_exact_replacement(self):
        from io import BytesIO
        def archive(dex, manifest, other=b"retain", signature=False):
            buf = BytesIO()
            with zipfile.ZipFile(buf, "w") as z:
                for name, data in ((build.COMPANION, dex), (build.MANIFEST, manifest), ("classes.dex", other)):
                    z.writestr(zipfile.ZipInfo(name, build.PROJECT_ZIP_TIMESTAMP), data)
                if signature:
                    z.writestr("META-INF/OLD.SF", b"stale")
            return zipfile.ZipFile(buf)
        with archive(b"old", b"old") as before, archive(b"new", b"version") as after:
            build.verify_replacement(before, after, b"new", b"version")
        with archive(b"old", b"old") as before, archive(b"new", b"version", b"changed") as after:
            with self.assertRaises(ValueError):
                build.verify_replacement(before, after, b"new", b"version")

        with archive(b"old", b"old", signature=True) as before, archive(b"new", b"version") as after:
            with self.assertRaisesRegex(ValueError, "Unexpected v1 signature"):
                build.verify_replacement(before, after, b"new", b"version")


if __name__ == "__main__":
    unittest.main()
