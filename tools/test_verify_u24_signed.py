import hashlib
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch
import zipfile

from verify_u24_signed import verify_candidate


class U24SigningFreezeTest(unittest.TestCase):
    def test_exact_prior_candidate_required_before_signing_check(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            previous, current, signed = (root / name for name in ("previous.apk", "current.apk", "signed.apk"))
            for path, data in ((previous, b"earlier"), (current, b"exact"), (signed, b"exact")):
                with zipfile.ZipFile(path, "w") as z:
                    z.writestr(zipfile.ZipInfo("classes5.dex", (2026, 1, 1, 0, 0, 0)), data)
            digest = hashlib.sha256(current.read_bytes()).hexdigest()
            with patch("verify_u24_signed.signed_identity") as identity:
                for unsigned, expected in ((previous, digest), (current, "wrong"), (signed, digest)):
                    with self.assertRaises(ValueError):
                        verify_candidate(unsigned, signed, root, expected)
                identity.assert_not_called()
                count, actual, size = verify_candidate(current, signed, root, digest)
                identity.assert_called_once_with(root, signed, "1626", "7.0.0")
                self.assertEqual((count, actual, size), (1, digest, signed.stat().st_size))


if __name__ == "__main__":
    unittest.main()
