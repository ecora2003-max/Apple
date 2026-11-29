#!/usr/bin/env python3
"""Verify that public review clips preserve recorded timing with only allowed pixels."""

import json
from pathlib import Path
import struct
import tempfile
import unittest

import numpy as np

from android_tv_visual import VisualError, WINSCOPE_MAGIC, detect, read_video
from export_synthetic_visual import PALETTE, export, mask_frame, review_clip
from test_android_tv import SYNTHETIC_SCENARIO, command, load_scenarios


class SyntheticReviewTest(unittest.TestCase):
    def setUp(self):
        self.tracks = load_scenarios(SYNTHETIC_SCENARIO)[0]["steps"][0]["visual"]["tracks"]

    def board(self, index):
        frame = np.zeros((720, 1280, 3), dtype=np.uint8)
        frame[:] = (16, 24, 39)
        frame[:130] = PALETTE["header"]
        frame[296:352, 280 + 12 * index:382 + 12 * index] = PALETTE["tile"]
        frame[568:648, 128:384] = PALETTE["left-focus"]
        frame[580:638, 524:756] = (255, 255, 255)
        return frame

    def test_unknown_pixels_are_replaced_and_tracks_are_verified(self):
        original = self.board(0)[::2, ::2]
        observed = {name: detect(original, track) for name, track in self.tracks.items()}
        masked = mask_frame(original, self.tracks, observed)
        self.assertEqual(tuple(masked[300, 300]), (0, 0, 0))
        self.assertEqual(tuple(masked[160, 150]), PALETTE["tile"])
        observed["tile"] = None
        with self.assertRaisesRegex(VisualError, "does not match"):
            mask_frame(original, self.tracks, observed)

    def test_private_run_is_rejected_before_opening_source_data(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            (root / "result.json").write_text(json.dumps({"app_kind": "private-apple-music"}), encoding="utf-8")
            with self.assertRaisesRegex(VisualError, "Only a complete synthetic"):
                export(root, root / "out", root / "private.apk", "aapt", "f" * 40)
            self.assertFalse((root / "out").exists())

    def test_review_encodes_only_known_regions_with_source_frame_cadence(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            label = "visual-positive-001"
            original = root / f"{label}.mp4"
            source_rgb = root / "source.rgb"
            source_rgb.write_bytes(b"".join(self.board(index).tobytes() for index in range(6)))
            command(["ffmpeg", "-v", "error", "-f", "rawvideo", "-pix_fmt", "rgb24", "-s", "1280x720",
                     "-framerate", "30", "-i", str(source_rgb), "-c:v", "libx264", "-threads", "2", "-pix_fmt", "yuv420p",
                     str(original)])
            times = [1_000_000_000 + round(index * 1e9 / 30) for index in range(6)]
            with original.open("ab") as video:
                video.write(WINSCOPE_MAGIC + struct.pack("<IqI6Q", 2, 0, 6, *times))
            _, pts, _, _ = read_video(original, "ffprobe", command)
            pixels = root / "decoded.rgb"
            command(["ffmpeg", "-v", "error", "-filter_threads", "2", "-i", str(original), "-vf", "scale=640:360",
                     "-pix_fmt", "rgb24", "-f", "rawvideo", str(pixels)])
            frames = np.memmap(pixels, mode="r", dtype=np.uint8, shape=(6, 360, 640, 3))
            rows = [{"frame": index, "elapsed_realtime_ns": times[index], "video_pts_ns": pts[index],
                     "boxes": {name: detect(frame, track) for name, track in self.tracks.items()}}
                    for index, frame in enumerate(frames)]
            (root / f"{label}.frames.jsonl").write_text("\n".join(map(json.dumps, rows)), encoding="utf-8")
            result = {"analyzed_frames": 6, "input_device_brackets_ns": [[1_010_000_000, 1_040_000_000]],
                      "max_frame_gap_ms": 33.33}
            output = root / "public"
            output.mkdir()
            review_clip(root, output, label, self.tracks, result)
            self.assertEqual(sorted(path.name for path in output.iterdir()), [f"{label}-masked.mp4", f"{label}-timing.json"])
            observed = json.loads((output / f"{label}-timing.json").read_text())
            self.assertEqual([row["elapsed_realtime_ns"] for row in observed["source_frames"]], times)


if __name__ == "__main__":
    unittest.main()
