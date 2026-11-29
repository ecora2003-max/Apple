#!/usr/bin/env python3
"""Negative controls for the evidence promotion gate; these are host tests."""
import unittest

from check_acceptance_coverage import qualifying_run


class AcceptanceEvidenceTests(unittest.TestCase):
    def make_run(self):
        return {
            "kind": "real-app", "status": "passed", "verifies": ["visual_runtime", "actual_app_runtime"],
            "apk_sha256": "a" * 64, "device": "private-device", "evidence": "private-bundle",
            "observed": "example measurement", "animations_enabled": True,
            "evidence_mode": "isolated-steps", "video_evidence": "private-video",
            "visual_results": [{"status": "passed", "video_sha256": "b" * 64,
                "coverage_errors": [], "criteria": "N24/calibration-1", "analyzed_frames": 48,
                "max_frame_gap_ms": 40, "sampling_limit_ms": 140,
                "checks": [{"id": "stable-end", "status": "passed", "violations": []}]}]
        }

    def test_qualifying_metadata(self):
        run = self.make_run()
        self.assertTrue(qualifying_run(run, "visual_runtime"))
        self.assertTrue(qualifying_run(run, "actual_app_runtime"))
        self.assertFalse(qualifying_run(run, "philips"))

    def test_non_real_sources_never_qualify(self):
        for kind in ("model", "static", "synthetic-visual", "abi-probe"):
            run = dict(self.make_run(), kind=kind)
            for field in ("visual_runtime", "actual_app_runtime", "philips"):
                self.assertFalse(qualifying_run(run, field))

    def test_context_only_disabled_animations_and_missing_hash(self):
        for changes in ({"evidence_mode": "full-case-video"}, {"animations_enabled": False},
                        {"video_evidence": None}, {"visual_results": []}, {"apk_sha256": ""}):
            self.assertFalse(qualifying_run(dict(self.make_run(), **changes), "visual_runtime"))

    def test_inconclusive_failed_or_undersampled_clip(self):
        for changes in ({"status": "inconclusive"}, {"coverage_errors": ["gap"]}, {"status": "failed"},
                        {"max_frame_gap_ms": 155.16}, {"max_frame_gap_ms": float("nan")},
                        {"sampling_limit_ms": 1000}, {"analyzed_frames": 1},
                        {"video_sha256": ""}, {"criteria": ""}, {"checks": []},
                        {"checks": [{"id": "x", "status": "passed", "violations": ["overlap"]}]}):
            run = self.make_run()
            run["visual_results"][0].update(changes)
            self.assertFalse(qualifying_run(run, "visual_runtime"), changes)


if __name__ == "__main__":
    unittest.main()
