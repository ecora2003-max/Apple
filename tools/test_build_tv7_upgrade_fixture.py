#!/usr/bin/env python3
"""Synthetic output safety regression; no original APK necessary."""
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

import build_tv7_upgrade_fixture as builder


class UpgradeBuildPreflight(unittest.TestCase):
    def test_existing_output_preserved(self):
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder)
            output = root / "candidate.apk"
            output.write_bytes(b"keep")
            with patch.object(builder, "verify") as mocked:
                with self.assertRaisesRegex(ValueError, "Choose a new private output"):
                    builder.build(root, root, root, root, output)
                mocked.assert_not_called()
            self.assertEqual(output.read_bytes(), b"keep")

    def test_absent_parent_fails_before_verification(self):
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder)
            with patch.object(builder, "verify") as mocked:
                with self.assertRaisesRegex(ValueError, "Choose a new private output"):
                    builder.build(root, root, root, root, root / "missing" / "candidate.apk")
                mocked.assert_not_called()

    def test_digest_failure_does_not_publish(self):
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder)
            aligned, output = root / 'private.apk', root / 'candidate.apk'
            aligned.write_bytes(b'own bytes')
            with patch.object(builder, 'sha256', side_effect=OSError('simulated read error')):
                with self.assertRaisesRegex(OSError, 'simulated read error'):
                    builder.publish_verified(aligned, output)
            self.assertFalse(output.exists())


if __name__ == "__main__":
    unittest.main()
