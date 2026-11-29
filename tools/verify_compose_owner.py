"""Verify the shared top-row Compose hooks against each preceding DEX patch."""

import hashlib
import re
import subprocess
import tempfile

from build_refresh_fixture import ABSOLUTE_CODE_ADDRESS, DEX_ADDRESS, SOURCE_INDEX, TABLE_INDEX
from verify_baseline import require

BRIDGE = "Ltv/applemusic/navigation/compose/PinnedTopComposeOwner;"
FRAGMENT = "Lcom/apple/android/music/common/fragment/MusicContentFragment;"
DECORATE = "decorate:(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Z)Ljava/lang/Object;"
TAG_MENU = "tagMenu:(Ljava/lang/Object;Ljava/lang/Object;)V"
TAG_TAB = "tagTab:(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V"
MODEL = "model:(Ljava/lang/Object;Ljava/lang/Object;)V"
BRANCH_TARGET = re.compile(r"([0-9a-f]{4,}) // [+-][0-9a-f]+$")


def decoration(registers):
    return (6, (f"invoke-static {{{registers}}}, {BRIDGE}.{DECORATE}",
                "move-result-object v4", "check-cast v4, LO0/i;"))


DISPATCH_HOOKS = {
    ("Lw0/Q1;", "c", "(LO0/i;Lpi/a;ZLV0/g0;Lw0/K1;LH0/h;Lz0/m;I)V"):
        {0xD7: decoration("v4, v7, v13, v3")},
    ("Lw0/k5;", "c", "(Lpi/a;LO0/i;ZLV0/g0;JJFLK/K;LQ/k;LH0/h;Lz0/m;II)V"):
        {0x6A: decoration("v4, v12, v0, v11")},
}

REFRESH_HOOKS = {
    (FRAGMENT, "f1", "(Lz0/m;I)V"):
        {0x4F: (3, (f"invoke-static {{v10, v1}}, {BRIDGE}.{TAG_MENU}",))},
    (FRAGMENT, "g1", "(Lcom/apple/android/music/common/A;JLpi/l;Lz0/m;I)V"):
        {pc: (3, (f"invoke-static {{v1, v2, v9}}, {BRIDGE}.{TAG_TAB}",)) for pc in (0xB4, 0x117)},
    ("Lcom/apple/android/music/common/fragment/j;", "invoke", "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"):
        {0x178: (3, (f"invoke-static {{v6, v0}}, {BRIDGE}.{MODEL}",))},
}


def dump(build_tools, path, expected):
    outside = hashlib.sha256()
    methods = {}
    owner = name = ""
    current = None
    with tempfile.TemporaryFile() as stderr:
        with subprocess.Popen([build_tools / "dexdump", "-d", path], stdout=subprocess.PIPE,
                              stderr=stderr, text=True, encoding="utf-8", errors="surrogateescape") as process:
            for raw in process.stdout:
                line = raw.strip()
                if line.startswith(("Processing ", "Opened ")):
                    continue
                if line.startswith("Class descriptor"):
                    owner = line.rsplit("'", 2)[1]
                    name = ""
                    current = None
                elif line.startswith("name "):
                    name = line.rsplit("'", 2)[1]
                    current = None
                elif line.startswith("type "):
                    key = (owner, name, line.rsplit("'", 2)[1])
                    if key in expected:
                        require(key not in methods, f"Duplicate Compose hook target {key}")
                        current = methods[key] = ([], [])
                if current is not None:
                    contract, code = current
                    if line.startswith(("type ", "access ", "registers ", "ins ", "outs ", "catches ")):
                        contract.append(line)
                    if "|" in line and DEX_ADDRESS.match(line):
                        op = line.split("|", 1)[1]
                        if not op.startswith("["):
                            pc, instruction = op.split(": ", 1)
                            code.append((int(pc, 16), TABLE_INDEX.sub("", instruction)))
                    continue
                if "|" in line and DEX_ADDRESS.match(line):
                    line = TABLE_INDEX.sub("", ABSOLUTE_CODE_ADDRESS.sub("", line.split("|", 1)[1]))
                elif line.startswith("source_file_idx"):
                    line = SOURCE_INDEX.sub("source_file_idx:", line)
                outside.update((line + "\n").encode("utf-8", "surrogateescape"))
            require(process.wait() == 0, f"Could not read Compose DEX {path.name}")
        stderr.seek(0)
        require(not stderr.read().strip(), f"Malformed metadata in Compose DEX {path.name}")
    require(methods.keys() == expected.keys(), f"Missing exact Compose hook method in {path.name}")
    return outside.digest(), methods


def normalize(code, hooks):
    # The original PCs are monotonic, so each insertion's serialized PC is shifted by preceding hooks.
    spans = []
    shift = 0
    for pc, (units, instructions) in sorted(hooks.items()):
        spans.append((pc + shift, pc + shift + units, instructions))
        shift += units

    def original_pc(pc):
        delta = 0
        for start, end, _ in spans:
            if pc < start:
                break
            require(pc >= end, "An original Compose branch targets the injected hook")
            delta += end - start
        return pc - delta

    for start, end, expected in spans:
        actual = [(pc, op) for pc, op in code if start <= pc < end]
        # A static invoke uses three code units, followed by move-result (one) and check-cast (two) if present.
        require(actual == [(start + delta, op) for delta, op in zip((0, 3, 4), expected)],
                f"Unexpected Compose hook at {start:#x}")

    result = []
    for pc, instruction in code:
        if any(start <= pc < end for start, end, _ in spans):
            continue
        if instruction.startswith(("if-", "goto")):
            target = BRANCH_TARGET.search(instruction)
            require(target is not None, "Unexpected Compose branch syntax")
            instruction = instruction[:target.start(1)] + f"{original_pc(int(target[1], 16)):04x}"
        require(not instruction.startswith(("packed-switch", "sparse-switch", "fill-array-data")),
                "Unexpected Compose switch or array payload")
        result.append((original_pc(pc), instruction))
    return result


def verify_pair(build_tools, original, patched, expected):
    original_digest, original_methods = dump(build_tools, original, expected)
    patched_digest, patched_methods = dump(build_tools, patched, expected)
    require(original_digest == patched_digest, "DEX disassembly changed outside the pinned Compose methods")
    for method, hooks in expected.items():
        original_contract, original_code = original_methods[method]
        patched_contract, patched_code = patched_methods[method]
        description = f"{method[0]}->{method[1]}{method[2]}"
        require(original_contract == patched_contract
                and sum(line.startswith("catches ") and line.endswith(": (none)")
                        for line in original_contract) == 1,
                f"Native Compose method access/register/catch contract changed: {description}")
        require(original_code and normalize(original_code, {}) == normalize(patched_code, hooks),
                f"Original Compose instructions or branch targets changed: {description}")


def verify_compose_owner(build_tools, original1, patched1, original2, patched2):
    verify_pair(build_tools, original1, patched1, DISPATCH_HOOKS)
    verify_pair(build_tools, original2, patched2, REFRESH_HOOKS)
