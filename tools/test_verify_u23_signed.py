import tempfile
import unittest
from pathlib import Path
import zipfile

from verify_u23_signed import verify_signing_payload


class SigningPayloadTest(unittest.TestCase):
    def zip(self, path, entries, method=zipfile.ZIP_DEFLATED, year=2026):
        with zipfile.ZipFile(path, "w") as archive:
            for name, value in entries:
                item = zipfile.ZipInfo(name, (year, 1, 1, 0, 0, 0))
                item.compress_type = method
                archive.writestr(item, value)

    def test_payload_identity_and_negative_controls(self):
        entries = [("AndroidManifest.xml", b"manifest"), ("classes.dex", b"native")]
        with tempfile.TemporaryDirectory() as directory:
            a, b = Path(directory) / "a.apk", Path(directory) / "b.apk"
            self.zip(a, entries)
            self.zip(b, entries)
            self.assertEqual(2, verify_signing_payload(a, b))
            # A signing block lives outside the ZIP payload; these mutations must never pass.
            for changed in (list(reversed(entries)), [(entries[0][0], b"different"), entries[1]],
                            entries + [("META-INF/CERT.RSA", b"certificate")]):
                self.zip(b, changed)
                with self.assertRaises((ValueError, RuntimeError, SystemExit)):
                    verify_signing_payload(a, b)
            self.zip(b, entries, method=zipfile.ZIP_STORED)
            with self.assertRaises((ValueError, RuntimeError, SystemExit)):
                verify_signing_payload(a, b)
            self.zip(b, entries, year=2025)
            with self.assertRaises((ValueError, RuntimeError, SystemExit)):
                verify_signing_payload(a, b)


if __name__ == "__main__":
    unittest.main()
