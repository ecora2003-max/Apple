#!/usr/bin/env python3
"""Inventory declared acceptance coverage in an authored scenario without running Android."""

import argparse
import json
from pathlib import Path
import re
import sys

from test_android_tv import CheckError, load_scenarios


INVENTORY = Path(__file__).resolve().parents[1] / "docs/acceptance-status.json"
ACCEPTANCE_PREFIX = re.compile(r"^([NFDMR]\d{2})(?:$|[-_])")


def declarations(scenarios, expected):
    declared = set()
    unmapped = []
    for case in scenarios:
        match = ACCEPTANCE_PREFIX.match(case["id"])
        if match is None:
            unmapped.append(case["id"])
        elif match[1] not in expected:
            raise CheckError("Scenario uses an unknown acceptance ID")
        else:
            declared.add(match[1])
    return {"source": "scenario declarations", "runtime_checks_performed": False,
            "declared": [name for name in expected if name in declared],
            "missing": [name for name in expected if name not in declared], "unmapped_cases": unmapped}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("scenario", type=Path)
    args = parser.parse_args()
    try:
        inventory = json.loads(INVENTORY.read_text(encoding="utf-8"))
        expected = [case["id"] for case in inventory["cases"]]
        scenario = load_scenarios(args.scenario)
        result = declarations(scenario, expected)
    except (CheckError, OSError, ValueError, KeyError, TypeError) as exc:
        print(f"Invalid scenario declaration: {exc}", file=sys.stderr)
        return 2
    print(json.dumps(result, indent=2))
    return 0


if __name__ == "__main__":
    sys.exit(main())
