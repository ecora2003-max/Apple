#!/usr/bin/env python3
"""Fail if acceptance IDs silently vanish or real-app/Philips success lacks actual evidence."""
import json
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parent.parent
specification = (ROOT / "docs/APPLE-MUSIC-TV-SPEZIFIKATION.md").read_text()
expected = re.findall(r"^\| ([NFDMR]\d\d) \|", specification, re.M)
data = json.loads((ROOT / "docs/acceptance-status.json").read_text())
cases = data["cases"]
ids = [case["id"] for case in cases]
assert len(expected) == len(set(expected)) == 52, "Unexpected specification ID set"
assert ids == expected, "Missing, duplicate or reordered acceptance IDs"
for case in cases:
    assert (ROOT / "docs" / case["evidence_note"]).is_file(), case["id"]
    for field, allowed in (
        ("actual_app_runtime", {"pending", "passed", "failed", "conditional", "native-external", "not-applicable"}),
        ("visual_runtime", {"pending", "passed", "failed", "conditional", "not-primary", "not-applicable"}),
        ("philips", {"pending", "passed", "failed", "conditional", "not-applicable"}),
    ):
        assert case[field] in allowed, (case["id"], field)
        if case[field] == "passed":
            qualifying = [
                run for run in case["runs"]
                if run.get("status") == "passed" and field in run.get("verifies", [])
                and run.get("kind") in ({"philips"} if field == "philips" else {"real-app", "philips"})
                and re.fullmatch("[0-9a-f]{64}", run.get("apk_sha256", ""))
                and run.get("device") and run.get("evidence") and run.get("observed")
                and (field != "visual_runtime" or run.get("animations_enabled") is True
                     and run.get("video_evidence"))
            ]
            assert qualifying, (case["id"], field, "No qualifying actual evidence")
print(f"Acceptance inventory: {len(cases)} IDs, {sum(c['actual_app_runtime']=='passed' for c in cases)} actual app runtime, "
      f"{sum(c['visual_runtime']=='passed' for c in cases)} actual visual, "
      f"{sum(c['philips']=='passed' for c in cases)} Philips passed")
