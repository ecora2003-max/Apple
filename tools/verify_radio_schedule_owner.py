"""Verify the exact Radio schedule stacked-list renderer hooks."""

import re
import subprocess

from verify_baseline import require
from verify_compose_owner import dump, normalize, verify_pair

BRIDGE = "Ltv/applemusic/navigation/feed/RadioScheduleOwner;"
OBJECTS = "Ljava/lang/Object;"


def bridge(registers, name, count, result="V"):
    return f"invoke-static {{{registers}}}, {BRIDGE}.{name}:({OBJECTS * count}){result}"


LIST_HOOKS = {
    ("LU/d;", "a", "(LO0/i;LU/P;LS/K0;LS/d$m;LO0/e$a;LO/C;ZLK/V0;Lpi/l;Lz0/m;II)V"):
        {0x162: (3, (bridge("v12, v3, v0", "list", 3),))},
}

ROW_HOOKS = {
    ("Lcom/apple/android/music/radio3/RadioScheduleFragment;", "v1", "(Ljava/util/List;Lz0/m;I)V"):
        {0xC8: (3, (bridge("v14, v1, v6, v3", "model", 4),))},
    ("Loa/n;", "a", "(LO0/i;ILjava/util/List;LW8/d;ZLjava/lang/String;Lpi/q;Lpi/p;ZLz0/m;I)V"):
        {0x178: (6, (bridge("v1, v6, v15", "decorate", 3, OBJECTS),
                      "move-result-object v1", "check-cast v1, LO0/i;"))},
}


def row_catches(build_tools, dex):
    owner = name = ""
    current = False
    ranges = []
    with subprocess.Popen([build_tools / "dexdump", "-d", dex], stdout=subprocess.PIPE, text=True,
                          encoding="utf-8", errors="surrogateescape") as process:
        for raw in process.stdout:
            line = raw.strip()
            if line.startswith("Class descriptor"):
                owner = line.rsplit("'", 2)[1]
                name = ""
                current = False
            elif line.startswith("name "):
                name = line.rsplit("'", 2)[1]
                current = False
            elif line.startswith("type "):
                current = owner == "Loa/n;" and name == "a" and (owner, name, line.rsplit("'", 2)[1]) in ROW_HOOKS
            elif current:
                bounds = re.fullmatch(r"0x([0-9a-f]+) - 0x([0-9a-f]+)", line)
                handler = re.fullmatch(r"(L[^;]+;) -> 0x([0-9a-f]+)", line)
                if bounds:
                    ranges.append((int(bounds[1], 16), int(bounds[2], 16)))
                elif handler:
                    ranges.append((handler[1], int(handler[2], 16)))
        require(process.wait() == 0, "Could not read native Radio row exceptions")
    return ranges


def verify_radio_schedule_owner(build_tools, input1, output1, input3, output3):
    verify_pair(build_tools, input1, output1, LIST_HOOKS)
    outside_before, original = dump(build_tools, input3, ROW_HOOKS)
    outside_after, patched = dump(build_tools, output3, ROW_HOOKS)
    require(outside_before == outside_after, "Unexpected DEX changes outside the Radio schedule renderers")
    for method, hooks in ROW_HOOKS.items():
        before_contract, before_code = original[method]
        after_contract, after_code = patched[method]
        require(before_contract == after_contract and normalize(before_code, {}) == normalize(after_code, hooks),
                f"Original Radio schedule method changed: {method}")
    before_ranges = [(0x191, 0x195), ("Ljava/lang/Exception;", 0x196),
                     (0x1a3, 0x1a7), ("Ljava/lang/Exception;", 0x1a8)]
    after_ranges = [(0x197, 0x19b), ("Ljava/lang/Exception;", 0x19c),
                    (0x1a9, 0x1ad), ("Ljava/lang/Exception;", 0x1ae)]
    require(row_catches(build_tools, input3) == before_ranges
            and row_catches(build_tools, output3) == after_ranges,
            "Radio schedule row exception boundaries or types changed")
