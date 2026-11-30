#!/usr/bin/env python3
"""Host-side checks for the TV harness. These do not execute Android or Apple Music."""

import json
from contextlib import redirect_stderr
import io
from pathlib import Path
import tempfile
from types import SimpleNamespace
import unittest
from unittest.mock import patch
import xml.etree.ElementTree as ET

from test_android_tv import (CheckError, PACKAGE, PROBE, Tv, crash_signals, installed_base_path,
                             leanback_component, load_scenarios, main, matches, visual)

SCREEN = ET.fromstring("""
<hierarchy>
  <node package="com.example.fixture" resource-id="test:layout/root" bounds="[0,0][1920,1080]">
    <node package="com.example.fixture" resource-id="test:id/header" bounds="[0,0][1920,80]"/>
    <node package="com.example.fixture" resource-id="test:id/item1" focused="true"
          selected="false" bounds="[7,90][130,180]"/>
    <node package="com.example.fixture" resource-id="test:id/item2" focused="false"
          selected="true" bounds="[7,180][130,270]"/>
  </node>
</hierarchy>
""")
ITEM = {"package": "com.example.fixture", "resource-id": "test:id/item1"}
GUARD = {"kind": "focus", "node": ITEM}


class HarnessTest(unittest.TestCase):
    def read_case(self, step):
        contents = {"cases": [{"id": "N01-smoke", "preconditions": [GUARD], "steps": [step]}]}
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "scenario.json"
            path.write_text(json.dumps(contents), encoding="utf-8")
            return load_scenarios(path)

    def test_ok_needs_its_own_guarded_step(self):
        with self.assertRaisesRegex(CheckError, "verified focused control"):
            self.read_case({"keys": ["OK"], "expect": [GUARD]})
        with self.assertRaisesRegex(CheckError, "verified focused control"):
            self.read_case({"keys": ["RIGHT", "OK"], "before": [GUARD], "expect": [GUARD]})
        self.assertEqual(len(self.read_case({"keys": ["OK"], "before": [GUARD], "expect": [GUARD]})), 1)

    def test_focus_does_not_treat_selection_as_focus(self):
        self.assertTrue(matches(GUARD, SCREEN))
        self.assertFalse(matches({"kind": "focus", "node": {"selected": "true"}}, SCREEN))
        duplicate_focus = ET.fromstring('<hierarchy><node focused="true"/><node focused="true"/></hierarchy>')
        self.assertFalse(matches({"kind": "focus", "node": {"focused": "true"}}, duplicate_focus))

    def test_layout_bounds_fit_and_move(self):
        header = {"resource-id": "test:id/header"}
        self.assertTrue(matches({"kind": "below", "node": ITEM, "reference": header}, SCREEN))
        root = {"resource-id": "test:layout/root"}
        self.assertTrue(matches({"kind": "inside", "node": ITEM, "reference": root}, SCREEN))
        previous = ET.fromstring('<hierarchy><node package="com.example.fixture" '
                                 'resource-id="test:id/item1" bounds="[7,85][130,175]"/></hierarchy>')
        self.assertTrue(matches({"kind": "bounds-changed", "node": ITEM}, SCREEN, previous))
        self.assertFalse(matches({"kind": "bounds-same", "node": ITEM}, SCREEN, previous))
        self.assertFalse(matches({"kind": "bounds-changed", "node": ITEM}, SCREEN, None))

    def test_crash_signals_are_app_and_time_specific(self):
        log = f"""
11.000 I am_crash: [3,{PACKAGE}]
20.001 I am_crash: [3,another.sample.app]
20.002 E AndroidRuntime: Process: {PACKAGE}, PID: 912
20.003 E DEBUG: >>> {PACKAGE} <<<
20.004 I am_anr: [3,{PACKAGE}]
"""
        self.assertEqual(crash_signals(log, 20), ["ANR", "Java/process crash", "native crash"])
        self.assertEqual(crash_signals(log, 21), [])

    def test_leanback_uses_the_apk_component(self):
        badging = "leanback-launchable-activity: name='com.example.tv.Television'  label='' icon='' banner=''"
        self.assertEqual(leanback_component(badging, "com.example.tv"), "com.example.tv/com.example.tv.Television")
        with self.assertRaisesRegex(CheckError, "Leanback launchable"):
            leanback_component("launchable-activity: name='com.example.tv.Phone'", "com.example.tv")

    def test_full_case_records_guarded_steps_without_isolated_recordings(self):
        with tempfile.TemporaryDirectory() as directory:
            tv = Tv(SimpleNamespace(full_case_video=True), Path(directory), {})
            steps = [{"keys": [key], "before": [GUARD], "expect": [GUARD], "visual": {"watch_ms": 300}}
                     for key in ("RIGHT", "LEFT")]
            case = {"id": "N04", "preconditions": [GUARD], "steps": steps}

            def record(_tv, label, run_steps):
                inputs = []
                outcome = run_steps(inputs, lambda: True)
                return outcome, Path(label + ".mp4"), 0, 500, inputs

            def inspect(_video, _start, _end, inputs, _command):
                self.assertEqual([item["keys"] for item in inputs], [["RIGHT"], ["LEFT"]])
                self.assertTrue(all(item["verified_after_elapsed_ns"] > 0 for item in inputs))
                return {"status": "recorded"}

            with (patch.object(tv, "wait_ui", return_value=(True, (SCREEN, b"xml"))),
                  patch.object(tv, "capture", return_value=(1920, 1080)),
                  patch.object(tv, "shell", return_value="7.10 14.00"),
                  patch.object(visual, "record_full_case", side_effect=record) as capture,
                  patch.object(visual, "record_video") as isolated,
                  patch.object(visual, "inject", return_value=[[100, 200]]),
                  patch.object(visual, "inspect_case_video", side_effect=inspect)):
                outcome = tv.run_case(case)
            self.assertEqual(outcome["status"], "passed")
            self.assertEqual(outcome["functional_status"], "passed")
            self.assertEqual(outcome["visual_assertions"], "not-run")
            self.assertEqual(outcome["visual"], [])
            self.assertEqual(outcome["full_case_video"]["status"], "recorded")
            capture.assert_called_once()
            isolated.assert_not_called()

    def test_probe_requires_instrumentation_native_result(self):
        with tempfile.TemporaryDirectory() as directory:
            report = {}
            tv = Tv(SimpleNamespace(probe_apk=Path("probe.apk")), Path(directory), report)
            with patch.object(tv, "install"), patch.object(tv, "adb") as adb:
                adb.return_value = SimpleNamespace(returncode=0, stderr=b"",
                                                   stdout=b"INSTRUMENTATION_CODE: -1\n")
                with self.assertRaisesRegex(CheckError, "did not execute"):
                    tv.run_probe()
                self.assertEqual(report["armv7_jni"], "failed")
                adb.return_value.stdout += b"INSTRUMENTATION_RESULT: armv7=137\n"
                tv.run_probe()
                self.assertEqual(report["armv7_jni"], "passed")

    def test_reuse_rejects_split_or_noncanonical_package_path(self):
        base = "/data/app/~~Base64_=+/com.apple.android.music-a=1/base.apk"
        self.assertEqual(installed_base_path(f"package:{base}"), base)
        for response in ("", f"package:{base}\npackage:/data/app/x/split_config.en.apk",
                         "package:/data/app/../system/base.apk", "package:/system/app/music/base.apk",
                         "package:/data/app/music;id/base.apk"):
            with self.subTest(response=response), self.assertRaises(CheckError):
                installed_base_path(response)

    def test_resume_checks_current_user_and_requires_exact_fixture_digest(self):
        base = "/data/app/~~app/com.apple.android.music-app/base.apk"
        with tempfile.TemporaryDirectory() as directory:
            tv = Tv(SimpleNamespace(), Path(directory), {})
            expected = "a" * 64
            with patch.object(tv, "shell", side_effect=["10", f"package:{base}", f"{expected}  {base}"]) as shell:
                self.assertEqual(tv.require_installed_fixture(PACKAGE, expected), "10")
                shell.assert_any_call("pm", "path", "--user", "10", PACKAGE)
            with patch.object(tv, "shell", side_effect=["11"]) as shell:
                with self.assertRaisesRegex(CheckError, "Android user changed"):
                    tv.require_installed_fixture(PACKAGE, expected, previous_user="10")
                shell.assert_called_once_with("am", "get-current-user")
            for actual in ("b" * 64 + f"  {base}", expected + "  /data/app/other/base.apk"):
                with patch.object(tv, "shell", side_effect=["10", f"package:{base}", actual]):
                    with self.assertRaisesRegex(CheckError, "Installed base APK SHA-256 differs"):
                        tv.require_installed_fixture(PACKAGE, expected)

    def test_valid_resume_preserves_prepared_app_and_checks_identity_at_end(self):
        badging = f"package: name='{PACKAGE}' versionCode='1614'\nleanback-launchable-activity: name='.TV'"
        with tempfile.TemporaryDirectory() as directory:
            out = Path(directory)
            apk = out / "fixture.apk"
            apk.write_bytes(b"authorized fixture bytes")
            report = {"armv7_jni": "passed", "app_launch": "not-run", "cases": []}
            tv = Tv(SimpleNamespace(aapt="aapt", reuse_installed=True), out, report)
            tv.installed_probe = True
            with (patch("test_android_tv.command", return_value=SimpleNamespace(stdout=badging.encode())),
                  patch("test_android_tv.abi_set", return_value={"armeabi-v7a"}),
                  patch.object(tv, "require_installed_fixture", return_value="10") as identity,
                  patch.object(tv, "shell", side_effect=["1024", "300", "1024"]) as shell,
                  patch.object(tv, "run_case", return_value={"status": "passed"}) as run_case,
                  patch.object(tv, "ui"), patch.object(tv, "capture"), patch.object(tv, "install") as install,
                  patch.object(tv, "adb") as adb):
                tv.run_app([{"id": "N07"}], apk, PACKAGE)
                tv.close()
                self.assertEqual(identity.call_count, 2)
                identity.assert_called_with(PACKAGE, report["apk_sha256"], previous_user="10")
                self.assertEqual(shell.call_count, 3)
                run_case.assert_called_once()
                install.assert_not_called()
                adb.assert_called_once_with("uninstall", PROBE, timeout=20)
            self.assertIsNone(tv.installed_app)
            self.assertEqual(report["app_launch"], "not-run")
            self.assertEqual(report["app_resume"], "verified")
            self.assertEqual(report["installed_apk_sha256"], report["apk_sha256"])
            self.assertEqual(report["apk_version_code"], "1614")

    def test_resume_identity_failure_prevents_scenarios_and_app_cleanup(self):
        badging = f"package: name='{PACKAGE}' versionCode='1614'\nleanback-launchable-activity: name='.TV'"
        with tempfile.TemporaryDirectory() as directory:
            out = Path(directory)
            apk = out / "fixture.apk"
            apk.write_bytes(b"authorized fixture bytes")
            tv = Tv(SimpleNamespace(aapt="aapt", reuse_installed=True), out, {"armv7_jni": "passed", "cases": []})
            with (patch("test_android_tv.command", return_value=SimpleNamespace(stdout=badging.encode())),
                  patch("test_android_tv.abi_set", return_value={"armeabi-v7a"}),
                  patch.object(tv, "require_installed_fixture", side_effect=CheckError("wrong fixture hash")),
                  patch.object(tv, "run_case") as run_case, patch.object(tv, "adb") as adb):
                with self.assertRaisesRegex(CheckError, "wrong fixture hash"):
                    tv.run_app([{"id": "N07"}], apk, PACKAGE)
                tv.close()
                run_case.assert_not_called()
                adb.assert_not_called()
                self.assertIsNone(tv.started)

    def test_resume_rejects_late_package_replacement(self):
        badging = f"package: name='{PACKAGE}' versionCode='1614'\nleanback-launchable-activity: name='.TV'"
        with tempfile.TemporaryDirectory() as directory:
            out = Path(directory)
            apk = out / "fixture.apk"
            apk.write_bytes(b"authorized fixture bytes")
            tv = Tv(SimpleNamespace(aapt="aapt", reuse_installed=True), out, {"armv7_jni": "passed", "cases": []})
            with (patch("test_android_tv.command", return_value=SimpleNamespace(stdout=badging.encode())),
                  patch("test_android_tv.abi_set", return_value={"armeabi-v7a"}),
                  patch.object(tv, "require_installed_fixture", side_effect=["10", CheckError("changed hash")]),
                  patch.object(tv, "shell", side_effect=["1024", "300"]),
                  patch.object(tv, "capture") as capture,
                  patch.object(tv, "run_case", return_value={"status": "passed"})):
                with self.assertRaisesRegex(CheckError, "changed hash"):
                    tv.run_app([{"id": "N07"}], apk, PACKAGE)
                capture.assert_not_called()
                self.assertNotIn("app_resume", tv.report)
                self.assertIsNone(tv.installed_app)

    def test_skipped_resume_guard_stops_later_cases_and_captures(self):
        badging = f"package: name='{PACKAGE}' versionCode='1614'\nleanback-launchable-activity: name='.TV'"
        with tempfile.TemporaryDirectory() as directory:
            out = Path(directory)
            apk = out / "fixture.apk"
            apk.write_bytes(b"authorized fixture bytes")
            tv = Tv(SimpleNamespace(aapt="aapt", reuse_installed=True), out, {"armv7_jni": "passed", "cases": []})
            with (patch("test_android_tv.command", return_value=SimpleNamespace(stdout=badging.encode())),
                  patch("test_android_tv.abi_set", return_value={"armeabi-v7a"}),
                  patch.object(tv, "require_installed_fixture", return_value="10"),
                  patch.object(tv, "shell", side_effect=["1024", "300"]),
                  patch.object(tv, "capture") as capture,
                  patch.object(tv, "wait_ui", return_value=(False, None)) as guard):
                cases = [{"id": "N07", "preconditions": [GUARD]}, {"id": "M07", "preconditions": [GUARD]}]
                with self.assertRaisesRegex(CheckError, "resumed scenario precondition"):
                    tv.run_app(cases, apk, PACKAGE)
                guard.assert_called_once()
                capture.assert_not_called()
                self.assertIsNone(tv.installed_app)

    def test_resume_diagnostics_extract_categories_without_saving_raw_logs(self):
        with tempfile.TemporaryDirectory() as directory:
            out = Path(directory)
            tv = Tv(SimpleNamespace(reuse_installed=True), out, {"app_launch": "not-run"})
            tv.app_under_test = PACKAGE
            tv.started = 20
            sample = f"20.001 I app: {PACKAGE} deliberately private value\n".encode()
            with patch.object(tv, "adb", return_value=SimpleNamespace(stdout=sample)):
                tv.diagnostics()
                self.assertEqual(tv.report["crash_signals"], [])
                self.assertFalse((out / "logcat.txt").exists())
                self.assertNotIn("deliberately private value", repr(tv.report))

    def test_fresh_mode_installs_launches_and_removes_its_app(self):
        badging = f"package: name='{PACKAGE}' versionCode='1614'\nleanback-launchable-activity: name='.TV'"
        with tempfile.TemporaryDirectory() as directory:
            out = Path(directory)
            apk = out / "fixture.apk"
            apk.write_bytes(b"authorized fixture bytes")
            report = {"armv7_jni": "passed", "app_launch": "not-run", "cases": []}
            tv = Tv(SimpleNamespace(aapt="aapt"), out, report)
            launched = SimpleNamespace(returncode=0, stdout=f"Status: ok\n{PACKAGE}".encode(), stderr=b"")
            with (patch("test_android_tv.command", return_value=SimpleNamespace(stdout=badging.encode())),
                  patch.object(tv, "install") as install, patch.object(tv, "shell", side_effect=["300", "1024", "1024"]),
                  patch.object(tv, "ui"), patch.object(tv, "capture"), patch.object(tv, "adb", return_value=launched) as adb,
                  patch.object(tv, "require_installed_fixture") as identity):
                tv.run_app([], apk, PACKAGE)
                tv.close()
                install.assert_called_once_with(apk, PACKAGE)
                identity.assert_not_called()
                self.assertEqual(adb.call_args_list[0].args[:4], ("shell", "am", "start", "-W"))
                adb.assert_called_with("uninstall", PACKAGE, timeout=20)
            self.assertEqual(report["app_launch"], "passed")
            self.assertNotIn("app_resume", report)

    def test_reuse_rejects_wipe_mode_and_ambiguous_initial_ui(self):
        with tempfile.TemporaryDirectory() as directory:
            base = Path(directory)
            scenario = base / "scenario.json"
            scenario.write_text(json.dumps({"cases": [{"id": "N07", "preconditions": [GUARD],
                "steps": [{"keys": ["UP"], "expect": [GUARD]}]}]}), encoding="utf-8")
            options = ["harness", "--reuse-installed", "--apk", str(base / "fixture.apk"), "--scenario", str(scenario),
                       "--probe-apk", str(base / "probe.apk"), "--out", str(base / "private-output")]
            for extra, phrase in [(["--avd", "never-wipe"], "already running private emulator"),
                                  ([], "concrete Apple Music starting-screen guard")]:
                with (self.subTest(extra=extra), patch("sys.argv", options + extra),
                      patch.object(Tv, "start") as start, redirect_stderr(io.StringIO()) as err):
                    self.assertEqual(main(), 2)
                    self.assertIn(phrase, err.getvalue())
                    start.assert_not_called()
                    self.assertFalse((base / "private-output").exists())

    def test_precondition_skip_never_sends_input(self):
        with tempfile.TemporaryDirectory() as directory:
            tv = Tv(SimpleNamespace(), Path(directory), {})
            case = {"id": "N01", "preconditions": [GUARD],
                    "steps": [{"keys": ["OK"], "before": [GUARD], "expect": [GUARD]}]}
            with patch.object(tv, "wait_ui", return_value=(False, None)), \
                    patch.object(tv, "capture"), patch.object(tv, "shell") as adb:
                self.assertEqual(tv.run_case(case)["status"], "skipped")
                adb.assert_not_called()


if __name__ == "__main__":
    unittest.main()
