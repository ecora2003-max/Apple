"""Private-payload-free U24 packaging regression checks."""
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

import build_u24_incremental as build
from test_build_u23_incremental import dex, zip_bytes


class U24PackagingTest(unittest.TestCase):
    def manifest_pair(self):
        old = bytearray(build.VERSION_OFFSET + 8)
        struct.pack_into("<II", old, build.VERSION_OFFSET - 4, 0x10000008, build.PREVIOUS_CODE)
        new = old.copy()
        struct.pack_into("<I", new, build.VERSION_OFFSET, build.VERSION_CODE)
        return bytes(old), bytes(new)

    def test_manifest_exactly_one_version_step(self):
        old, new = self.manifest_pair()
        with patch.object(build, "U23_MANIFEST", hashlib.sha256(old).hexdigest()), \
                patch.object(build, "U24_MANIFEST", hashlib.sha256(new).hexdigest()):
            self.assertEqual(build.upgrade_manifest(old), new)
            with self.assertRaisesRegex(ValueError, "Unexpected U23 manifest"):
                build.upgrade_manifest(new)
        with patch.object(build, "U23_MANIFEST", hashlib.sha256(old).hexdigest()), \
                self.assertRaisesRegex(ValueError, "Unexpected U24 manifest"):
            build.upgrade_manifest(old)

    def test_decoded_manifest_rejects_drift(self):
        old = build.SHARED_UID + "\n    A: android:versionCode(0x0101021b)=(type 0x10)0x659\n"
        new = old.replace("0x659", "0x65a")
        build.verify_version_tree(old, new)
        for changed in (old, new + "extra", new.replace(build.SHARED_UID, "different")):
            with self.assertRaises(ValueError):
                build.verify_version_tree(old, changed)

    def test_replacement_is_exact_and_ordered(self):
        fixed = {"classes4.dex": b"four",
                 "lib/armeabi-v7a/x.so": b"native", "res/layout/x.xml": b"resource"}
        changes = {name: name.encode() for name in build.CHANGED_ENTRIES}
        old = dict(fixed, **{name: b"old" for name in changes})
        new = dict(old, **changes)
        with zipfile.ZipFile(BytesIO(zip_bytes(old))) as source:
            with zipfile.ZipFile(BytesIO(zip_bytes(new))) as candidate:
                build.verify_replacement(source, candidate, changes)
                with self.assertRaisesRegex(ValueError, "replacement set"):
                    build.verify_replacement(source, candidate, {**changes, "classes4.dex": b"four"})
            for name in fixed:
                with zipfile.ZipFile(BytesIO(zip_bytes({**new, name: b"drift"}))) as candidate, \
                        self.assertRaisesRegex(ValueError, "payload change"):
                    build.verify_replacement(source, candidate, changes)
            with zipfile.ZipFile(BytesIO(zip_bytes(dict(reversed(new.items()))))) as candidate, \
                    self.assertRaisesRegex(ValueError, "order changed"):
                build.verify_replacement(source, candidate, changes)

    def test_pinned_source_build_and_late_failure_leave_no_candidate(self):
        old, new = self.manifest_pair()
        with tempfile.TemporaryDirectory() as directory, ExitStack() as stack:
            d = Path(directory)
            prior, editor = d / "u23.apk", d / "editor.jar"
            payloads = {build.MANIFEST: old}
            payloads.update({n: dex(n.encode()) for n in build.U23_DEX})
            for i in range(25):
                payloads[f"lib/armeabi-v7a/{i}.so"] = bytes([i])
            prior.write_bytes(zip_bytes(payloads))
            editor.write_bytes(b"synthetic tool")
            native = {name: dex(("owner-patch:" + name).encode()) for name in build.CHANGED_NATIVE}
            companion = dex(b"new-companion")

            def mock(key, *args, **kw):
                return stack.enter_context(patch.object(build, key, *args, **kw))

            mock("U23_SHA", hashlib.sha256(prior.read_bytes()).hexdigest())
            mock("U23_MANIFEST", hashlib.sha256(old).hexdigest())
            mock("U24_MANIFEST", hashlib.sha256(new).hexdigest())
            mock("U23_DEX", {n: hashlib.sha256(payloads[n]).hexdigest() for n in build.U23_DEX})
            mock("APKEDITOR_SHA256", hashlib.sha256(editor.read_bytes()).hexdigest())
            identity = mock("signed_identity")
            mock("bridge_references", side_effect=lambda data: {hashlib.sha256(data).hexdigest()})
            mock("native_stages", return_value={name: (("exact-owner:" + name, None),)
                                                  for name in build.CHANGED_NATIVE})

            def patch_native(before, work, *args):
                self.assertEqual(before.read_bytes(), payloads[before.name])
                out = work / ("owner-" + before.name)
                out.write_bytes(native[before.name])
                return out
            mock("apply_stages", side_effect=patch_native)
            compile_mock = mock("compile_navigation", return_value=companion)
            mock("verify_library_reorder_arity")
            atmos = mock("verify_atmos_preserved")
            old_tree = build.SHARED_UID + "\n    A: android:versionCode(0x0101021b)=(type 0x10)0x659\n"

            def build_tool(bt, program, *args):
                if program == "zipalign" and args[0] == "-P":
                    shutil.copyfile(args[-2], args[-1])
                if program == "aapt":
                    return old_tree if args[-2].name == "verified-u23.apk" else old_tree.replace("0x659", "0x65a")
                return ""
            mock("run_build_tool", side_effect=build_tool)
            out = d / "u24.apk"
            with redirect_stdout(StringIO()):
                build.advance(prior, out, editor, d, d, "java")
            self.assertEqual(identity.call_args.args[-2:], ("1625", "7.0.0"))
            with zipfile.ZipFile(out) as z:
                self.assertEqual(z.read(build.MANIFEST), new)
                for name, data in native.items():
                    self.assertEqual(z.read(name), data)
                self.assertEqual(z.read(build.COMPANION_DEX), companion)
                self.assertEqual(z.read("classes4.dex"), payloads["classes4.dex"])
            self.assertEqual(atmos.call_count, 1)
            self.assertEqual(atmos.call_args.args[-2].name, "classes3.dex")
            self.assertEqual(len(compile_mock.call_args.args[-1]), 4)
            with self.assertRaisesRegex(ValueError, "new private output"):
                build.advance(prior, out, editor, d, d, "java")
            mock("verify_version_tree", side_effect=ValueError("late failure"))
            failed = d / "failed.apk"
            with self.assertRaisesRegex(ValueError, "late failure"):
                build.advance(prior, failed, editor, d, d, "java")
            self.assertFalse(failed.exists())
            self.assertEqual(prior.read_bytes(), zip_bytes(payloads))

if __name__ == "__main__":
    unittest.main()
