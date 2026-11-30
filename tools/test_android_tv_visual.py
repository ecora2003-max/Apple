#!/usr/bin/env python3
"""Test video decoding/analysis and recording evidence contracts on the host."""

from copy import deepcopy
from contextlib import nullcontext
import json
from pathlib import Path
import struct
import tempfile
from types import SimpleNamespace
import unittest
from unittest.mock import MagicMock, patch

import numpy as np

import android_tv_visual as visual
from test_android_tv import SYNTHETIC_SCENARIO, command, load_scenarios, slug


class VisualHarnessTest(unittest.TestCase):
    def setUp(self):
        scenario = load_scenarios(SYNTHETIC_SCENARIO)
        self.spec = scenario[0]["steps"][0]["visual"]
        self.epoch = 20_000_000_000
        self.brackets = [[self.epoch + 100_000_000, self.epoch + 145_000_000]]

    def make_video(self, path, *, overlap=False, clock_drift=False):
        width, height, count = 320, 180, 40
        frames = np.zeros((count, height, width, 3), dtype=np.uint8)
        for index, frame in enumerate(frames):
            frame[:] = [16, 24, 39]
            frame[:32, :] = [152, 96, 184]
            # Same starting and final images for both clips. An isolated overlap occurs on frame 9.
            center = int(width * (0.25 + 0.5 * min(1, max(0, (index - 6) / 12))))
            y = 21 if overlap and index == 9 else 81
            frame[y - 7:y + 7, center - 12:center + 12] = [64, 224, 160]
            if index < 5:
                frame[145:160, 40:90] = [230, 192, 64]
            else:
                frame[145:160, 230:280] = [230, 192, 64]
        raw = path.with_suffix(".rgb")
        raw.write_bytes(frames.tobytes())
        command(["ffmpeg", "-v", "error", "-f", "rawvideo", "-pix_fmt", "rgb24", "-s", f"{width}x{height}",
                 "-framerate", "30", "-i", str(raw), "-c:v", "libx264", "-threads", "2", "-pix_fmt", "yuv420p", str(path)])
        times = [self.epoch + round(index * 1_000_000_000 / 30) for index in range(count)]
        if clock_drift:
            times[-1] += 15_000_000
        with path.open("ab") as video:
            video.write(visual.WINSCOPE_MAGIC + struct.pack("<IqI", 2, 0, count) + struct.pack(f"<{count}Q", *times))

    def test_decode_positive_and_one_frame_regression(self):
        with tempfile.TemporaryDirectory() as temp:
            clean = Path(temp) / "clean.mp4"
            marked = Path(temp) / "overlap.mp4"
            self.make_video(clean)
            self.make_video(marked, overlap=True)
            positive = visual.analyze_video(clean, self.spec, self.brackets, (1920, 1080), command)
            self.assertEqual(positive["status"], "passed", positive)
            self.assertEqual(positive["max_frame_gap_ms"], 33.33)
            self.assertTrue(clean.with_suffix(".frames.jsonl").is_file())
            negative = visual.analyze_video(marked, self.spec, self.brackets, (1920, 1080), command)
            self.assertEqual(negative["status"], "failed", negative)
            failed = [check for check in negative["checks"] if check["status"] == "failed"]
            self.assertEqual([(check["id"], check["failed_frames"]) for check in failed], [("no-header-overlap", [9])])
            self.assertTrue(marked.with_name("overlap-frame-0009.png").is_file())
            # H.264 can encode identical source frames slightly differently after a transient.
            end = lambda video: json.loads(video.with_suffix(".frames.jsonl").read_text().splitlines()[-1])["boxes"]
            for track, clean_box in end(clean).items():
                marked_box = end(marked)[track]
                if clean_box is None:
                    self.assertIsNone(marked_box)
                else:
                    for initial, regressed in zip(clean_box, marked_box):
                        self.assertAlmostEqual(initial, regressed, delta=0.006)

    def test_evidence_gap_is_not_a_pass(self):
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp) / "rendered.mp4"
            self.make_video(path)
            self.spec["max_frame_gap_ms"] = 20
            result = visual.analyze_video(path, self.spec, self.brackets, (1920, 1080), command)
            self.assertEqual(result["status"], "inconclusive")
            self.assertEqual(len(result["coverage_errors"]), 1)

    def test_clock_drift_is_rejected(self):
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp) / "drift.mp4"
            self.make_video(path, clock_drift=True)
            with self.assertRaisesRegex(visual.VisualError, "PTS disagree"):
                visual.analyze_video(path, self.spec, self.brackets, (1920, 1080), command)

    def test_continuous_case_reports_one_video_and_all_key_brackets(self):
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp) / "full.mp4"
            self.make_video(path)
            inputs = [{"step": 1, "keys": ["RIGHT"], "device_brackets_ns": self.brackets,
                       "verified_after_elapsed_ns": self.epoch + 400_000_000},
                      {"step": 2, "keys": ["LEFT"], "device_brackets_ns": [[self.epoch + 700_000_000, self.epoch + 750_000_000]],
                       "verified_after_elapsed_ns": self.epoch + 950_000_000}]
            result = visual.inspect_case_video(path, self.epoch + 50_000_000, self.epoch + 1_200_000_000, inputs, command)
            self.assertEqual(result["status"], "recorded")
            self.assertEqual(result["scope"], "continuous-context")
            self.assertEqual(result["inputs"], inputs)
            self.assertTrue(all(window["frame_count"] > 0 for window in result["step_windows"]))
            self.assertEqual(len(path.with_suffix(".frames.jsonl").read_text().splitlines()), 40)
            too_short = visual.inspect_case_video(path, self.epoch + 50_000_000, self.epoch + 1_500_000_000, inputs, command)
            self.assertEqual(too_short["status"], "inconclusive")
            no_step_frame = deepcopy(inputs)
            no_step_frame[0].update(device_brackets_ns=[[self.epoch + 101_000_000, self.epoch + 105_000_000]],
                                    verified_after_elapsed_ns=self.epoch + 110_000_000)
            unobserved = visual.inspect_case_video(path, self.epoch + 50_000_000, self.epoch + 1_200_000_000,
                                                   no_step_frame, command)
            self.assertEqual(unobserved["status"], "inconclusive")
            self.assertEqual(unobserved["step_windows"][0]["frame_count"], 0)

    def test_return_motion_rejects_late_stale_redirect(self):
        spec = load_scenarios(SYNTHETIC_SCENARIO)[2]["steps"][0]["visual"]
        check = next(check for check in spec["checks"] if check["kind"] == "motion")
        brackets = [[100_000_000, 120_000_000], [300_000_000, 320_000_000]]
        values = [0.25, 0.31, 0.41, 0.51, 0.45, 0.35, 0.25, 0.25, 0.25, 0.25, 0.25]
        frames = [{"frame": index, "elapsed_realtime_ns": 75_000_000 + 100_000_000 * index,
                   "boxes": {"tile": (value - .03, .4, value + .03, .5)}} for index, value in enumerate(values)]
        result = visual.evaluate(check, frames, brackets, 1_060_000_000, 120)
        self.assertEqual(result["status"], "passed", result)
        late_key = [brackets[0], [500_000_000, 520_000_000]]
        result = visual.evaluate(check, frames, late_key, 1_060_000_000, 120)
        self.assertIn("return movement preceded the last input", result["violations"])
        changed = deepcopy(frames)
        changed[8]["boxes"]["tile"] = (.31, .4, .37, .5)
        result = visual.evaluate(check, changed, brackets, 1_060_000_000, 120)
        self.assertEqual(result["status"], "failed")
        self.assertIn("unexpected reversal", result["violations"])

        wide_end = dict(check, end=[0.15, 0.55])
        result = visual.evaluate(wide_end, frames, brackets, 1_060_000_000, 120)
        self.assertEqual(result["status"], "failed")
        self.assertIn("motion did not connect the expected start and final positions", result["violations"])

    def test_video_config_requires_timing_and_valid_cross_check_references(self):
        self.spec["order"][0]["first"] = "a non-event"
        with self.assertRaisesRegex(visual.VisualError, "event order"):
            visual.validate_visual(self.spec, 1, slug)
        with self.assertRaisesRegex(visual.VisualError, "explicit interval"):
            visual.validate_visual(self.spec, 2, slug)

    def test_legacy_device_timestamps_have_strict_count_and_order(self):
        sample = visual.LEGACY_MAGIC + struct.pack("<IQQ", 2, 123, 1_234)
        self.assertEqual(visual.elapsed_timestamps(sample, 2), [123_000, 1_234_000])
        with self.assertRaisesRegex(visual.VisualError, "frame counts"):
            visual.elapsed_timestamps(sample, 3)
        with self.assertRaisesRegex(visual.VisualError, "increasing"):
            visual.elapsed_timestamps(visual.LEGACY_MAGIC + struct.pack("<IQQ", 2, 123, 123), 2)
        self.assertEqual(visual.clock_ns("105.23 87.43"), 105_230_000_000)

    def test_animations_restore_original_settings_after_error(self):
        values = dict(zip(visual.SCALES, ("null", "0", "0.5")))
        tv = SimpleNamespace(report={}, shell=MagicMock())

        def shell(_root, verb, _scope, key, *setting):
            if verb == "get":
                return values[key]
            values[key] = setting[0] if setting else "null"
            return ""

        tv.shell.side_effect = shell
        with self.assertRaisesRegex(RuntimeError, "capture failed"):
            with visual.animations(tv):
                self.assertEqual(set(values.values()), {"1.0"})
                raise RuntimeError("capture failed")
        self.assertEqual(list(values.values()), ["null", "0", "0.5"])

    def test_warmup_uses_no_navigation_key_and_rejects_private_mode(self):
        tv = SimpleNamespace(report={"app_kind": "synthetic-visual"}, shell=MagicMock())
        with patch.object(visual, "screenrecord", return_value=nullcontext((Path("warmup.mp4"), lambda: True))) as recorder:
            visual.warm_up_synthetic(tv)
            self.assertEqual(tv.report["synthetic_recorder_warmup"], "completed")
            tv.shell.assert_any_call("input", "keyevent", "KEYCODE_UNKNOWN", timeout=5)
            tv.report["app_kind"] = "private-apple-music"
            with self.assertRaisesRegex(visual.VisualError, "restricted to the synthetic fixture"):
                visual.warm_up_synthetic(tv)
            recorder.assert_called_once_with(tv, "synthetic-warmup", time_limit=10)

    def test_native_deadlines_are_separate_from_capture_spacing(self):
        stats = """---PROFILEDATA---
Flags,IntendedVsync,FrameDeadline,FrameCompleted,
0,100,120,117,
0,200,220,240,
1,300,320,330,
0,400,9223372036854775807,405,
---PROFILEDATA---"""
        self.assertEqual(visual.hardware_frames(stats), {"valid_rows": 2, "missed_deadlines": 1})

    def test_protected_axis_catches_transient_scroll_but_not_horizontal_focus_growth(self):
        check = {"id": "no-vertical-scroll", "kind": "axis-static", "track": "tile",
                 "axis": "y", "max_drift": 0.003}
        frames = [
            {"frame": 0, "elapsed_realtime_ns": 80_000_000, "boxes": {"tile": (0.1, 0.3, 0.3, 0.5)}},
            {"frame": 1, "elapsed_realtime_ns": 140_000_000, "boxes": {"tile": (0.3, 0.293, 0.514, 0.507)}},
            {"frame": 2, "elapsed_realtime_ns": 250_000_000, "boxes": {"tile": (0.5, 0.293, 0.714, 0.507)}},
        ]
        args = ([[100_000_000, 120_000_000]], 250_000_000, 60)
        result = visual.evaluate(check, frames, *args)
        self.assertEqual(result["status"], "passed", result)
        # Same final frame: regression only during the intervening animation.
        frames[1]["boxes"]["tile"] = (0.3, 0.303, 0.514, 0.517)
        result = visual.evaluate(check, frames, *args)
        self.assertEqual(result["status"], "failed", result)
        self.assertEqual(result["max_center_drift"], 0.01)
        frames[1]["boxes"]["tile"] = None
        self.assertIn("track missing", visual.evaluate(check, frames, *args)["violations"])
        spec = deepcopy(self.spec)
        spec["checks"].append(check)
        visual.validate_visual(spec, 1, slug)
        spec["checks"][-1] = dict(check, axis="z")
        with self.assertRaisesRegex(visual.VisualError, "Axis-static"):
            visual.validate_visual(spec, 1, slug)

    def test_scale_brightness_and_layout_gap_use_distinct_observations(self):
        region = {"region": [0, 0, 1, 1], "percentile": 50}
        initial_image = np.full((10, 20, 3), 200, dtype=np.uint8)
        final_image = np.full_like(initial_image, 160)
        # A few saturated pixels should not skew the ROI's median brightness.
        final_image[0, :, :] = 255
        luma = [visual.sample_luma(image, region) for image in (initial_image, final_image)]
        top = (0.0, 0.0, 1.0, 0.17)
        initial = {"frame": 0, "elapsed_realtime_ns": 90_000_000, "luma": {"peer": luma[0]},
                   "boxes": {"target": (0.20, 0.30, 0.40, 0.50), "header": top}}
        final = {"frame": 1, "elapsed_realtime_ns": 290_000_000, "luma": {"peer": luma[1]},
                 "boxes": {"target": (0.193, 0.293, 0.407, 0.507), "header": top}}
        checks = [
            {"id": "focus-scale", "kind": "scale", "track": "target", "phase": "final",
             "width_ratio": [1.06, 1.08], "height_ratio": [1.06, 1.08]},
            {"id": "peer-dim", "kind": "brightness", "track": "peer", "phase": "final",
             "ratio": [0.75, 0.85], "min_baseline": 40},
            {"id": "header-gap", "kind": "gap", "track": "header", "other": "target", "axis": "y",
             "range": [0.12, 0.14], "phase": "all"},
        ]
        result = [visual.evaluate(check, [initial, final], [[100_000_000, 120_000_000]], 290_000_000, 40)
                  for check in checks]
        self.assertEqual([check["status"] for check in result], ["passed"] * 3)
        self.assertEqual(result[0]["width_ratio_range"], [1.07, 1.07])
        self.assertEqual(result[1]["measured_range"], [0.8, 0.8])
        self.assertEqual(result[2]["measured_range"], [0.123, 0.13])


if __name__ == "__main__":
    unittest.main()
