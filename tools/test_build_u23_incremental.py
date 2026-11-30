"""U23 packaging checks using synthetic DEX headers, manifests and ZIP archives."""
from contextlib import ExitStack, redirect_stdout
import hashlib
from io import BytesIO, StringIO
from pathlib import Path
import shutil
import struct
import tempfile
import unittest
from unittest.mock import patch
import zipfile
import zlib

import build_u23_incremental as build


def dex(marker):
    data = bytearray(112)
    data[:8] = b"dex\n038\0"
    data.extend(marker)
    struct.pack_into("<I", data, 32, len(data))
    data[12:32] = hashlib.sha1(data[32:]).digest()
    struct.pack_into("<I", data, 8, zlib.adler32(data[12:]))
    return bytes(data)


def zip_bytes(payloads):
    result = BytesIO()
    with zipfile.ZipFile(result, "w") as out:
        for name, payload in payloads.items():
            stamp = build.PROJECT_ZIP_TIMESTAMP if name == build.COMPANION_DEX else (2023, 3, 1, 2, 2, 2)
            out.writestr(zipfile.ZipInfo(name, stamp), payload)
    return result.getvalue()


class U23Test(unittest.TestCase):
    def test_pristine_dex_toolbar_stage_precedes_tab_surface(self):
        names = [name for name, _ in build.native_stages()["classes.dex"]]
        self.assertEqual(names, ["PatchToolbarMenuEntry", "PatchTopTabSurfaceBounds"])

    def test_version_change_and_manifest_preflight(self):
        manifest = bytearray(build.VERSION_OFFSET + 8)
        struct.pack_into("<II", manifest, build.VERSION_OFFSET - 4, 0x10000008, build.PREVIOUS_CODE)
        with patch.object(build, "U22_MANIFEST", hashlib.sha256(manifest).hexdigest()):
            result = build.upgrade_manifest(manifest)
        expected = manifest.copy()
        struct.pack_into("<I", expected, build.VERSION_OFFSET, 1625)
        self.assertEqual(result, expected)
        with self.assertRaisesRegex(ValueError, "Unexpected U22 manifest"):
            build.upgrade_manifest(manifest)
        struct.pack_into("<I", manifest, build.VERSION_OFFSET - 4, 0x10000003)
        with patch.object(build, "U22_MANIFEST", hashlib.sha256(manifest).hexdigest()), \
                self.assertRaisesRegex(ValueError, "typed version field"):
            build.upgrade_manifest(manifest)

    def test_decoded_manifest_rejects_other_changes(self):
        old = build.SHARED_UID + "\n    A: android:versionCode(0x0101021b)=(type 0x10)0x658\n"
        new = old.replace("0x658", "0x659")
        build.verify_version_tree(old, new)
        for after in (old, new + "extra", new.replace(build.SHARED_UID, "different")):
            with self.assertRaises(ValueError):
                build.verify_version_tree(old, after)
        with self.assertRaises(ValueError):
            build.verify_version_tree(old + "versionCodeMajor", new + "versionCodeMajor")

    def test_dex_header_size_and_digests(self):
        payload = dex(b"stage")
        build.check_dex(payload, "stage")
        for offset in (0, 7, 8, 12, 32, 111):
            damaged = bytearray(payload)
            damaged[offset] ^= 1
            with self.subTest(offset=offset), self.assertRaises(ValueError):
                build.check_dex(damaged, "stage")
        with self.assertRaises(ValueError):
            build.check_dex(b"dex", "stage")

    def test_each_stage_is_verified_before_next_stage(self):
        for fail in (False, True):
            with self.subTest(fail=fail), tempfile.TemporaryDirectory() as directory:
                work = Path(directory)
                original = work / "source.dex"
                original.write_bytes(dex(b"orig"))
                events = []

                def patch_source(argv, check):
                    self.assertTrue(check)
                    before, after = argv[-2:]
                    events.append(("patch", before.name, after.name))
                    after.write_bytes(dex(after.stem.encode()))

                def verify(bt, before, after):
                    events.append(("verify", before.name, after.name))
                    if fail:
                        raise ValueError("native owner mismatch")

                stages = (("first", verify), ("second", verify))
                with patch.object(build.subprocess, "run", side_effect=patch_source):
                    if fail:
                        with self.assertRaisesRegex(ValueError, "native owner mismatch"):
                            build.apply_stages(original, work, work, work, "java", stages)
                    else:
                        result = build.apply_stages(original, work, work, work, "java", stages)
                        self.assertEqual(result.name, "second.dex")
                expected = [("patch", "source.dex", "first.dex"), ("verify", "source.dex", "first.dex")]
                if not fail:
                    expected += [("patch", "first.dex", "second.dex"), ("verify", "first.dex", "second.dex")]
                self.assertEqual(events, expected)

    def test_stage_cannot_rewrite_its_verified_preimage(self):
        with tempfile.TemporaryDirectory() as folder:
            work = Path(folder)
            original = work / "before.dex"
            original.write_bytes(dex(b"original"))

            def overwrite_input(argv, check):
                before, after = argv[-2:]
                before.chmod(0o600)
                before.write_bytes(dex(b"unexpected input mutation"))
                after.write_bytes(dex(b"new"))

            stages = (("patch", None),)
            with patch.object(build.subprocess, "run", side_effect=overwrite_input), \
                    self.assertRaisesRegex(ValueError, "SHA-256"):
                build.apply_stages(original, work, work, work, "java", stages)

    def test_only_reviewed_zip_payloads_may_change(self):
        unchanged = {"classes4.dex": b"four",
                     "lib/armeabi-v7a/example.so": b"native", "res/example": b"resource"}
        old = dict(unchanged, **{n: b"old" for n in build.CHANGED_ENTRIES})
        changes = {n: (n + " next").encode() for n in build.CHANGED_ENTRIES}
        new = dict(old, **changes)
        with zipfile.ZipFile(BytesIO(zip_bytes(old))) as source:
            with zipfile.ZipFile(BytesIO(zip_bytes(new))) as target:
                build.verify_replacement(source, target, changes)
                with self.assertRaisesRegex(ValueError, "replacement set"):
                    build.verify_replacement(source, target, {**changes, "classes4.dex": b"four"})
            for path in unchanged:
                with self.subTest(path=path), zipfile.ZipFile(BytesIO(zip_bytes({**new, path: b"drift"}))) as target, \
                        self.assertRaisesRegex(ValueError, "payload change"):
                    build.verify_replacement(source, target, changes)
            with zipfile.ZipFile(BytesIO(zip_bytes(dict(reversed(new.items()))))) as target, \
                    self.assertRaisesRegex(ValueError, "order changed"):
                build.verify_replacement(source, target, changes)

    def test_synthetic_package_and_late_failure_cleanup(self):
        old_native, new_native = dex(b"native22"), dex(b"native23")
        companion = dex(b"companion23")
        manifest = bytearray(build.VERSION_OFFSET + 8)
        struct.pack_into("<II", manifest, build.VERSION_OFFSET - 4, 0x10000008, 1624)
        original_tree = build.SHARED_UID + "\n    A: android:versionCode(0x0101021b)=(type 0x10)0x658\n"
        with tempfile.TemporaryDirectory() as folder, ExitStack() as mocks:
            work = Path(folder)
            prior, editor = work / "in.apk", work / "editor.jar"
            payloads = {build.MANIFEST: manifest, build.MAIN_ACTIVITY_DEX: old_native,
                        build.COMPANION_DEX: dex(b"companion22"), "classes.dex": b"one",
                        "classes3.dex": b"atmos", "classes4.dex": b"four"}
            for i in range(25):
                payloads[f"lib/armeabi-v7a/test{i}.so"] = bytes([i])
            prior.write_bytes(zip_bytes(payloads))
            editor.write_bytes(b"reviewed synthetic tool")
            def mock(key, **options):
                return mocks.enter_context(patch.object(build, key, **options))

            for key, data in (("U22_SHA", prior.read_bytes()), ("U22_MANIFEST", manifest),
                              ("APKEDITOR_SHA256", editor.read_bytes()),):
                mocks.enter_context(patch.object(build, key, hashlib.sha256(data).hexdigest()))

            before_dex = {n: hashlib.sha256(payloads[n]).hexdigest() for n in build.U22_NATIVE}
            mocks.enter_context(patch.object(build, "U22_NATIVE", before_dex))
            mock("native_stages", return_value={n: [(n, None)] for n in before_dex})
            atmos = mock("verify_atmos_preserved")

            def stage(original, dest, bt, apkeditor, java, sequence):
                self.assertEqual(original.read_bytes(), payloads[original.name])
                self.assertEqual(sequence, [(original.name, None)])
                result = dest / ("reviewed-" + original.name)
                result.write_bytes(new_native if original.name == build.MAIN_ACTIVITY_DEX
                                   else payloads[original.name] + b"-changed")
                return result

            def sdk(bt, utility, *args):
                if utility == "zipalign":
                    if "-c" not in args:
                        shutil.copyfile(args[-2], args[-1])
                    return ""
                self.assertEqual(utility, "aapt")
                with zipfile.ZipFile(args[-2]) as archive:
                    code = struct.unpack_from("<I", archive.read(build.MANIFEST), build.VERSION_OFFSET)[0]
                return original_tree.replace("0x658", hex(code))

            signed = mock("signed_identity")
            mock("apply_stages", side_effect=stage)
            mock("bridge_references", side_effect=lambda data: {data})
            compiler = mock("compile_navigation", return_value=companion)
            mock("verify_library_reorder_arity")
            mock("run_build_tool", side_effect=sdk)
            output = work / "u23.apk"
            with redirect_stdout(StringIO()):
                build.advance(prior, output, editor, work, work, "java")
            self.assertEqual(signed.call_args.args[2:], ("1624", "7.0.0"))
            self.assertEqual(compiler.call_args.args[-1], {b"one-changed", new_native, b"atmos-changed", b"four"})
            with zipfile.ZipFile(output) as built:
                self.assertEqual(built.read(build.COMPANION_DEX), companion)
                self.assertEqual(built.read(build.MAIN_ACTIVITY_DEX), new_native)
                self.assertEqual(built.read("classes3.dex"), b"atmos-changed")
            self.assertEqual(atmos.call_args.args[1].name, "classes3.dex")
            self.assertEqual(atmos.call_args.args[2].name, "reviewed-classes3.dex")
            self.assertEqual(output.stat().st_mode & 0o777, 0o600)
            rejected = work / "late-failure.apk"
            mock("verify_version_tree", side_effect=ValueError("decoded mismatch"))
            with self.assertRaisesRegex(ValueError, "decoded mismatch"):
                build.advance(prior, rejected, editor, work, work, "java")
            self.assertEqual(set(work.iterdir()), {prior, editor, output})

    def test_rejected_preflight_never_publishes(self):
        with tempfile.TemporaryDirectory() as directory:
            work = Path(directory)
            prior, output = work / "in.apk", work / "out.apk"
            prior.write_bytes(b"untrusted")
            with patch.object(build, "signed_identity") as verify_identity, self.assertRaises(ValueError):
                build.advance(prior, output, work, work, work, "java")
            verify_identity.assert_not_called()
            self.assertFalse(output.exists())
            self.assertEqual(list(work.iterdir()), [prior])
            output.write_bytes(b"already built")
            with self.assertRaisesRegex(ValueError, "new private output"):
                build.advance(prior, output, work, work, work, "java")
            self.assertEqual(output.read_bytes(), b"already built")


if __name__ == "__main__":
    unittest.main()
