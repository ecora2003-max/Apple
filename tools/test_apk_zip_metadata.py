#!/usr/bin/env python3
"""ZIP metadata regressions using generated fixtures without Android tooling."""
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
from zipfile import ZipFile, ZipInfo, ZIP_DEFLATED

import build_tv_basis as build


CANONICAL_DATE = (1980, 1, 1, 0, 0, 0)
ORIGINAL_DATE = (2019, 6, 15, 12, 34, 56)
OTHER_DATE = (2025, 2, 4, 16, 18, 20)
SIGNATURE_NAMES = (
    "META-INF/MANIFEST.MF", "META-INF/example.SF", "META-INF/example.rsa",
    "META-INF/SIG-EXAMPLE", "stamp-cert-sha256",
)


def write_entry(archive, name, data, date=ORIGINAL_DATE, compressed=False):
    entry = ZipInfo(name, date)
    entry.external_attr = 0o100640 << 16
    entry.internal_attr = 1
    entry.comment = b"example entry comment"
    entry.extra = b"\xa0\x7f\x01\x00\x40"
    if compressed:
        entry.compress_type = ZIP_DEFLATED
    archive.writestr(entry, data)


def original_metadata(entry):
    return (entry.date_time, entry.compress_type, entry.create_system, entry.create_version,
            entry.extract_version, entry.comment, entry.extra, entry.internal_attr, entry.external_attr)


class ApkZipMetadataTest(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory(prefix="apk-zip-metadata-")
        self.addCleanup(directory.cleanup)
        self.root = Path(directory.name)

    def fixture(self, name, companion_date=None, signatures=False):
        path = self.root / name
        with ZipFile(path, "w") as archive:
            write_entry(archive, "classes2.dex", b"synthetic original DEX", compressed=True)
            write_entry(archive, "lib/armeabi-v7a/libsample.so", b"synthetic original library")
            write_entry(archive, "META-INF/LICENSE", b"synthetic original license", compressed=True)
            write_entry(archive, "assets/classes5.dex", b"unrelated original entry")
            if companion_date is not None:
                write_entry(archive, "classes5.dex", b"old generated companion", companion_date, compressed=True)
            if signatures:
                for entry in SIGNATURE_NAMES:
                    write_entry(archive, entry, b"synthetic source signature metadata")
        return path

    def rewrite(self, source, name, replacements=None, additions=None):
        output = self.root / name
        with ZipFile(source) as original:
            dex = build.payload_hashes(original, build.DEX_ENTRY.fullmatch)
            libs = build.payload_hashes(original, build.native_library)
        build.replace_payload(source, output, replacements or {}, dex, libs, additions)
        return output

    def test_new_entries_do_not_take_the_wall_clock(self):
        source = self.fixture("original.apk")
        added = {"classes5.dex": b"new generated companion", "assets/own-index": b"new generated index"}
        with patch("zipfile.time.time", return_value=946684800):
            first = self.rewrite(source, "first.apk", additions=added)
        with patch("zipfile.time.time", return_value=1577836800):
            second = self.rewrite(source, "second.apk", additions=added)
        self.assertEqual(first.read_bytes(), second.read_bytes())
        with ZipFile(first) as archive:
            for name, data in added.items():
                self.assertEqual(archive.read(name), data)
                self.assertEqual(archive.getinfo(name).date_time, CANONICAL_DATE)
                self.assertEqual(archive.getinfo(name).compress_type, ZIP_DEFLATED)

    def test_replaced_companion_is_independent_of_inherited_date(self):
        first_source = self.fixture("old-first.apk", companion_date=ORIGINAL_DATE)
        second_source = self.fixture("old-second.apk", companion_date=OTHER_DATE)
        replacements = {"classes5.dex": b"new generated companion"}
        first = self.rewrite(first_source, "first.apk", replacements=replacements)
        second = self.rewrite(second_source, "second.apk", replacements=replacements)
        self.assertNotEqual(first_source.read_bytes(), second_source.read_bytes())
        self.assertEqual(first.read_bytes(), second.read_bytes())
        with ZipFile(first) as archive, ZipFile(first_source) as original:
            self.assertEqual(archive.read("classes5.dex"), replacements["classes5.dex"])
            actual = original_metadata(archive.getinfo("classes5.dex"))
            self.assertEqual(actual[0], CANONICAL_DATE)
            self.assertEqual(actual[1:], original_metadata(original.getinfo("classes5.dex"))[1:])

    def test_original_and_untouched_companion_metadata_stays_as_supplied(self):
        source = self.fixture("original.apk", companion_date=OTHER_DATE)
        replacements = {"classes2.dex": b"patched original DEX", "assets/classes5.dex": b"patched asset"}
        output = self.rewrite(source, "rewritten.apk", replacements=replacements)
        with ZipFile(source) as original, ZipFile(output) as rewritten:
            self.assertEqual(original.namelist(), rewritten.namelist())
            for name in original.namelist():
                with self.subTest(name=name):
                    self.assertEqual(original_metadata(rewritten.getinfo(name)),
                                     original_metadata(original.getinfo(name)))
                    self.assertEqual(rewritten.read(name), replacements.get(name, original.read(name)))

    def test_original_signature_metadata_is_removed(self):
        path = self.fixture("signed-source.apk", signatures=True)
        output = self.rewrite(path, "unsigned-output.apk")
        with ZipFile(output) as archive:
            self.assertTrue(set(SIGNATURE_NAMES).isdisjoint(archive.namelist()))
            self.assertEqual(archive.read("META-INF/LICENSE"), b"synthetic original license")

    def test_signature_metadata_cannot_be_written_to_unsigned_output(self):
        source = self.fixture("source.apk", signatures=True)
        for arguments in ({"replacements": {"META-INF/example.SF": b"new"}},
                          {"additions": {"META-INF/NEW.EC": b"new"}},
                          {"additions": {"stamp-cert-sha256": b"new"}}):
            with self.subTest(arguments=arguments):
                target = "must-not-exist.apk"
                with self.assertRaisesRegex(ValueError, "signature metadata"):
                    self.rewrite(source, target, **arguments)
                self.assertFalse((self.root / target).exists())


if __name__ == "__main__":
    unittest.main()
