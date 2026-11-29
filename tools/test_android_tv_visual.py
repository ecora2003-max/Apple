#!/usr/bin/env python3
"""Test video decoding/analysis and recording evidence contracts on the host."""

from copy import deepcopy
import json
from pathlib import Path
import struct
import tempfile
from types import SimpleNamespace
import unittest
from unittest.mock import MagicMock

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

    def test_return_motion_rejects_late_stale_redirect(self):
        spec = load_scenarios(SYNTHETIC_SCENARIO)[2]["steps"][0]["visual"]
        check = next(check for check in spec["checks"] if check["kind"] == "motion")
        brackets = [[100_000_000, 120_000_000], [300_000_000, 320_000_000]]
        values = [0.25, 0.31, 0.41, 0.51, 0.45, 0.35, 0.25, 0.25, 0.25, 0.25, 0.25]
        frames = [{"frame": index, "elapsed_realtime_ns": 75_000_000 + 100_000_000 * index,
                   "boxes": {"tile": (value - .03, .4, value + .03, .5)}} for index, value in enumerate(values)]
        result = visual.evaluate(check, frames, brackets, 1_060_000_000, 120)
        self.assertEqual(result["status"], "passed", result)
        changed = deepcopy(frames)
        changed[8]["boxes"]["tile"] = (.31, .4, .37, .5)
        result = visual.evaluate(check, changed, brackets, 1_060_000_000, 120)
        self.assertEqual(result["status"], "failed")
        self.assertIn("unexpected reversal", result["violations"])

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

    def test_native_deadlines_are_separate_from_capture_spacing(self):
        stats = """---PROFILEDATA---
Flags,IntendedVsync,FrameDeadline,FrameCompleted,
0,100,120,117,
0,200,220,240,
1,300,320,330,
0,400,9223372036854775807,405,
---PROFILEDATA---"""
        self.assertEqual(visual.hardware_frames(stats), {"valid_rows": 2, "missed_deadlines": 1})


if __name__ == "__main__":
    unittest.main()
