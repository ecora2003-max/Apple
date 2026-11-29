#!/usr/bin/env python3
"""Host-side checks for the TV harness. These do not execute Android or Apple Music."""

import json
from pathlib import Path
import tempfile
from types import SimpleNamespace
import unittest
from unittest.mock import patch
import xml.etree.ElementTree as ET

from test_android_tv import CheckError, PACKAGE, Tv, crash_signals, leanback_component, load_scenarios, matches, visual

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
