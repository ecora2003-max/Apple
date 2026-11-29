#!/usr/bin/env python3
"""Validate public acceptance metadata, without accessing private evidence payloads."""
import json
import math
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parent.parent


def digest(value):
    return isinstance(value, str) and bool(re.fullmatch("[0-9a-f]{64}", value))


def finite_number(value):
    return type(value) in (int, float) and math.isfinite(value)


def visual_pass(run):
    """A recorded contextual clip alone never constitutes visual approval."""
    if run.get("animations_enabled") is not True or run.get("evidence_mode") not in (
            "isolated-steps", "philips-observed"):
        return False
    # Public metadata describes and hashes, but never embeds, private evidence.
    clips = run.get("visual_results")
    if not isinstance(clips, list) or not clips or not run.get("video_evidence"):
        return False
    for clip in clips:
        if not isinstance(clip, dict) or clip.get("status") != "passed" or clip.get("coverage_errors") != []:
            return False
        if not digest(clip.get("video_sha256")) or not clip.get("criteria"):
            return False
        frames = clip.get("analyzed_frames")
        gap, limit = clip.get("max_frame_gap_ms"), clip.get("sampling_limit_ms")
        if type(frames) is not int or frames < 2 or not finite_number(gap) or not finite_number(limit):
            return False
        if not 0 < gap <= limit <= 250:
            return False
        checks = clip.get("checks")
        if not isinstance(checks, list) or not checks or any(
            not isinstance(check, dict) or not check.get("id") or check.get("status") != "passed"
            or check.get("violations") != []
            for check in checks
        ):
            return False
    return True


def qualifying_run(run, field):
    return (
        isinstance(run, dict) and run.get("status") == "passed" and field in run.get("verifies", [])
        and run.get("kind") in ({"philips"} if field == "philips" else {"real-app", "philips"})
        and digest(run.get("apk_sha256")) and run.get("device") and run.get("evidence") and run.get("observed")
        and (field != "visual_runtime" or visual_pass(run))
    )


def validate(data, expected, root=ROOT):
    cases = data["cases"]
    ids = [case["id"] for case in cases]
    assert len(expected) == len(set(expected)) == 52, "Unexpected specification ID set"
    assert ids == expected, "Missing, duplicate or reordered acceptance IDs"
    for case in cases:
        assert (root / "docs" / case["evidence_note"]).is_file(), case["id"]
        for field, allowed in (
            ("actual_app_runtime", {"pending", "passed", "failed", "conditional", "native-external", "not-applicable"}),
            ("visual_runtime", {"pending", "passed", "failed", "conditional", "not-primary", "not-applicable"}),
            ("philips", {"pending", "passed", "failed", "conditional", "not-applicable"}),
        ):
            assert case[field] in allowed, (case["id"], field)
            if case[field] == "passed":
                assert any(qualifying_run(run, field) for run in case["runs"]), (
                    case["id"], field, "No qualifying actual evidence")
    return cases


def main():
    specification = (ROOT / "docs/APPLE-MUSIC-TV-SPEZIFIKATION.md").read_text()
    expected = re.findall(r"^\| ([NFDMR]\d\d) \|", specification, re.M)
    data = json.loads((ROOT / "docs/acceptance-status.json").read_text())
    cases = validate(data, expected)
    print(f"Acceptance inventory: {len(cases)} IDs, {sum(c['actual_app_runtime']=='passed' for c in cases)} actual app runtime, "
          f"{sum(c['visual_runtime']=='passed' for c in cases)} actual visual, "
          f"{sum(c['philips']=='passed' for c in cases)} Philips passed")


if __name__ == "__main__":
    main()
