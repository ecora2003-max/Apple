"""Verify the pinned New EditorialElement producer, pager, and artwork hooks."""

from verify_baseline import require
from verify_compose_owner import BRANCH_TARGET, dump, normalize, verify_pair

BRIDGE = "Ltv/applemusic/navigation/feed/NewEditorialShelfOwner;"
INVOKE = "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"
PRODUCER = ("LO9/n;", "invoke", INVOKE)
ARTWORK = ("LO9/e;", "a", "(LO0/i;ILjava/util/List;LW8/d;ZLjava/lang/String;Lpi/q;Lpi/p;ZLz0/m;I)V")
PAGER = {
    ("LRb/I4;", "invoke", INVOKE): {
        0x59: (3, (f"invoke-static {{v0, v14}}, {BRIDGE}.pager:(Ljava/lang/Object;Ljava/lang/Object;)V",)),
    },
}
MODEL = {
    0xFB: (3, (f"invoke-static {{v0, v12}}, {BRIDGE}.model:(Ljava/lang/Object;Ljava/lang/Object;)V",)),
}
ARTWORK_START = 0x1BE
ARTWORK_END = ARTWORK_START + 8
ARTWORK_CODE = (
    (0, "move-object/from16 v1, v19"),
    (2, f"invoke-static {{v1, v5, v10}}, {BRIDGE}.decorate:"
        "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"),
    (5, "move-result-object v19"),
    (6, "check-cast v19, LO0/i;"),
)


def strip_artwork_hook(code):
    require([(pc - ARTWORK_START, op) for pc, op in code if ARTWORK_START <= pc < ARTWORK_END]
            == list(ARTWORK_CODE), "Unexpected artwork modifier hook")

    def original_pc(pc):
        require(not ARTWORK_START <= pc < ARTWORK_END, "Branch points into New artwork hook")
        return pc if pc < ARTWORK_START else pc - 8

    result = []
    for pc, instruction in code:
        if ARTWORK_START <= pc < ARTWORK_END:
            continue
        if instruction.startswith(("if-", "goto")):
            target = BRANCH_TARGET.search(instruction)
            require(target is not None, "Unexpected New artwork branch syntax")
            instruction = instruction[:target.start(1)] + f"{original_pc(int(target[1], 16)):04x}"
        require(not instruction.startswith(("packed-switch", "sparse-switch", "fill-array-data")),
                "Unexpected New artwork switch or array payload")
        result.append((original_pc(pc), instruction))
    return result


def verify_new_editorial_owner(build_tools, before2, after2, before3, after3):
    original_digest, original = dump(build_tools, before2, {PRODUCER: MODEL, ARTWORK: {}})
    patched_digest, patched = dump(build_tools, after2, {PRODUCER: MODEL, ARTWORK: {}})
    require(original_digest == patched_digest, "DEX changed outside the pinned New EditorialElement methods")
    for key in (PRODUCER, ARTWORK):
        old_contract, old_code = original[key]
        new_contract, new_code = patched[key]
        require(old_contract == new_contract and old_code
                and sum(line.startswith("catches ") and line.endswith(": (none)") for line in old_contract) == 1,
                f"New EditorialElement native method contract changed: {key}")
        native_code = normalize(new_code, MODEL) if key == PRODUCER else strip_artwork_hook(new_code)
        require(normalize(old_code, {}) == native_code, f"New EditorialElement native body changed: {key}")
    verify_pair(build_tools, before3, after3, PAGER)
