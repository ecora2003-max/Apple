#!/usr/bin/env python3
"""Preflight regressions use only synthetic bytes; no private APK or external tools."""
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
import hashlib

import build_wave16_incremental as build


class Wave16PreflightTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory(prefix="wave16-preflight-")
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)
        self.prior = self.root / "prior.apk"
        self.prior.write_bytes(b"synthetic fixture bytes")
        self.output = self.root / "next.apk"
        self.editor = self.root / "editor.jar"
        self.editor.write_bytes(b"synthetic tool bytes")

    def run_advance(self):
        build.advance(self.prior, self.output, self.editor, self.root, self.root, "unused")

    def test_unknown_prior_hash_is_rejected(self):
        with self.assertRaisesRegex(ValueError, "W15 archive hash mismatch"):
            self.run_advance()
        self.assertFalse(self.output.exists())
        self.assertEqual(self.prior.read_bytes(), b"synthetic fixture bytes")

    def test_existing_output_is_not_overwritten(self):
        self.output.write_bytes(b"keep")
        with self.assertRaisesRegex(ValueError, "Choose a new private output"):
            self.run_advance()
        self.assertEqual(self.output.read_bytes(), b"keep")

    def test_wrong_editor_rejected_before_patch(self):
        pinned = hashlib.sha256(self.prior.read_bytes()).hexdigest()
        with patch.object(build, "W15_SHA", pinned):
            with self.assertRaisesRegex(ValueError, "unexpected SHA-256"):
                self.run_advance()
        self.assertFalse(self.output.exists())


if __name__ == "__main__":
    unittest.main()
