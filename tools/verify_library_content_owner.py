"""Verify Library hooks, branches and unchanged Refresh/Toolbar methods in classes2.dex."""

from pathlib import Path
import sys

from verify_baseline import require
from verify_compose_owner import BRANCH_TARGET, dump

PREFIX = "Lcom/apple/android/music/library3/"
FRAGMENT = PREFIX + "LibraryComposeContentFragment;"
PIN = PREFIX + "librarypin/LibraryPinKt;"
MEDIA = "Lcom/apple/android/music/mediaapi/models/MediaEntity;"
LIB_MODEL = "Lcom/apple/android/music/library/model/"
BRIDGE = "Ltv/applemusic/navigation/library/LibraryContentOwner;"
OBJECT = "Ljava/lang/Object;"


def call(name, params, registers, result="V"):
    return f"invoke-static {{{registers}}}, {BRIDGE}.{name}:({params}){result}"


def decorate(name, count, registers, register, move=None):
    instructions = [
        (0, call(name, OBJECT * count, registers, OBJECT)),
        (3, f"move-result-object v{register}"),
        (4, f"check-cast v{register}, LO0/i;"),
    ]
    if move is None:
        return 6, instructions
    return 8, [(0, move)] + [(offset + 2, instruction) for offset, instruction in instructions]


HOOKS = {
    (FRAGMENT, "w1", "(Lz0/m;I)V"): {
        0x53B: decorate("grid", 4, "v3, v4, v11, v12", 3),
    },
    (PREFIX + "f;", "invoke", f"({OBJECT}){OBJECT}"): {
        0x2CC: (5, [(0, "move-object/from16 v1, v22"),
                     (2, call("model", OBJECT * 2, "v1, v6"))]),
    },
    (PREFIX + "n0;", "f", f"(LDk/q;{LIB_MODEL}LibrarySections;{LIB_MODEL}LibraryState;Lpi/a;Lz0/m;I)V"): {
        0x161: decorate("category", 3, "v5, v9, v11", 22, "move-object/from16 v5, v22"),
    },
    (PREFIX + "n0;", "k", f"({MEDIA}ILcom/apple/android/music/library2/LibraryViewModel;LS/t;LBa/c;Lz0/m;I)V"): {
        0x223: decorate("recent", 3, "v0, v6, v15", 0),
        0x302: decorate("recentArtwork", 3, "v11, v1, v2", 11, "move-object/from16 v2, v45"),
    },
    (PIN, "a", f"({MEDIA}Lz0/m;I)V"): {
        0x1D9: decorate("pinArtwork", 2, "v9, v3", 9),
    },
    (PIN, "b", f"(LDk/q;{MEDIA}Lpi/a;Lpi/a;Lpi/a;ZLpi/l;Lz0/m;I)V"): {
        0x1D0: decorate("pin", 3, "v13, v8, v15", 13),
    },
    (FRAGMENT, "onHiddenChanged", "(Z)V"): {
        3: (3, [(0, call("hidden", OBJECT + "Z", "v0, v1"))]),
    },
    (FRAGMENT, "onDestroyView", "()V"): {
        0: (3, [(0, call("detach", OBJECT, "v4"))]),
    },
}


def normalize(code, hooks):
    ranges = []
    shift = 0
    for pc, (units, expected) in sorted(hooks.items()):
        start = pc + shift
        end = start + units
        actual = [(address - start, op) for address, op in code if start <= address < end]
        require(actual == expected, f"Unexpected Library hook at {start:#x}: {actual}")
        ranges.append((start, end))
        shift += units

    def original_pc(address):
        delta = 0
        for start, end in ranges:
            if address < start:
                break
            require(address >= end, "Stock branch targets injected Library instructions")
            delta += end - start
        return address - delta

    normalized = []
    for address, instruction in code:
        if any(start <= address < end for start, end in ranges):
            continue
        if instruction.startswith(("if-", "goto")):
            target = BRANCH_TARGET.search(instruction)
            require(target is not None, "Unrecognized Library branch")
            instruction = instruction[:target.start(1)] + f"{original_pc(int(target[1], 16)):04x}"
        require(not instruction.startswith(("packed-switch", "sparse-switch", "fill-array-data")),
                "Unsupported Library switch or array payload")
        normalized.append((original_pc(address), instruction))
    return normalized


def verify_library_content_owner(build_tools, original, patched):
    original_digest, original_methods = dump(build_tools, original, HOOKS)
    patched_digest, patched_methods = dump(build_tools, patched, HOOKS)
    require(original_digest == patched_digest, "Library patch changed instructions outside pinned methods")
    for method, expected in HOOKS.items():
        base_contract, base_code = original_methods[method]
        result_contract, result_code = patched_methods[method]
        require(base_contract == result_contract
                and sum(line.startswith("catches ") and line.endswith(": (none)")
                        for line in base_contract) == 1,
                f"Library register/access/catch contract changed: {method}")
        require(normalize(base_code, {}) == normalize(result_code, expected),
                f"Stock Library instructions or branches changed: {method}")


if __name__ == "__main__":
    if len(sys.argv) != 4:
        sys.exit("Usage: verify_library_content_owner.py BUILD_TOOLS ORIGINAL_DEX PATCHED_DEX")
    verify_library_content_owner(*(Path(arg) for arg in sys.argv[1:]))
    print("Library owner hooks and unchanged native instructions verified.")
