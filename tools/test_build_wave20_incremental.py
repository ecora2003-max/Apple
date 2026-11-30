"""No private APK: preflight and unchanged payload/compression regression."""
import hashlib
import io
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
import zipfile

import build_wave20_incremental as build


def archive(payload=b"new", other=b"original", compression=zipfile.ZIP_STORED,
            timestamp=build.PROJECT_ZIP_TIMESTAMP, other_timestamp=(2021, 1, 1, 0, 0, 0), reverse=False):
    data = io.BytesIO()
    with zipfile.ZipFile(data, "w") as z:
        entries = [(zipfile.ZipInfo("classes.dex", other_timestamp), other, compression),
                   (zipfile.ZipInfo(build.COMPANION, timestamp), payload, zipfile.ZIP_STORED)]
        for info, data_bytes, method in reversed(entries) if reverse else entries:
            z.writestr(info, data_bytes, compress_type=method)
    return zipfile.ZipFile(data)


class Wave20Test(unittest.TestCase):
    def test_wrong_input_and_existing_output_fail_before_write(self):
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder)
            prior, output = root / "input.apk", root / "output.apk"
            prior.write_bytes(b"wrong")
            with self.assertRaisesRegex(ValueError, "W19 archive hash mismatch"):
                build.advance(prior, output, root, root, "unused")
            self.assertFalse(output.exists())
            output.write_bytes(b"retain")
            with self.assertRaisesRegex(ValueError, "Choose a new private output"):
                build.advance(prior, output, root, root, "unused")
            self.assertEqual(output.read_bytes(), b"retain")

    def test_verified_input_snapshot_survives_caller_path_replacement(self):
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder)
            prior, snapshot = root / "caller.apk", root / "snapshot.apk"
            prior.write_bytes(b"authorized")
            with patch.object(build, "W19_SHA", hashlib.sha256(b"authorized").hexdigest()):
                build.snapshot_input(prior, snapshot)
                prior.unlink()
                prior.write_bytes(b"different")
                self.assertEqual(snapshot.read_bytes(), b"authorized")
                with self.assertRaisesRegex(ValueError, "W19 archive hash mismatch"):
                    build.snapshot_input(prior, root / "wrong-snapshot.apk")

    def test_only_own_companion_may_change(self):
        with archive(b"old") as source, archive() as candidate:
            build.verify_replacement(source, candidate, b"new")
        for kwargs in ({"other": b"changed"}, {"compression": zipfile.ZIP_DEFLATED},
                       {"timestamp": (2020, 1, 1, 0, 0, 0)}, {"payload": b"wrong"},
                       {"other_timestamp": (2020, 1, 1, 0, 0, 0)}, {"reverse": True}):
            with self.subTest(kwargs=kwargs), archive(b"old") as source, archive(**kwargs) as candidate:
                with self.assertRaises(ValueError):
                    build.verify_replacement(source, candidate, b"new")


if __name__ == "__main__":
    unittest.main()
