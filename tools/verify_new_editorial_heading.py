"""Verify the New room-heading modifier hook and every unchanged DEX instruction."""

from verify_baseline import require
from verify_compose_owner import BRANCH_TARGET, dump, normalize

METHOD = ("LRb/Z3;", "a", "(LO0/i;Ljava/lang/String;LRb/V3;ZLpi/a;Lz0/m;II)V")
BRIDGE = "Ltv/applemusic/navigation/feed/NewEditorialShelfOwner;"
START = 0x1AB
END = START + 8
HOOK = (
    (0, "move-object/from16 v12, v29"),
    (2, f"invoke-static {{v12, v0, v9, v3}}, {BRIDGE}.heading:"
        "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"),
    (5, "move-result-object v29"),
    (6, "check-cast v29, LO0/i;"),
)


def remove_hook(code):
    require([(pc - START, op) for pc, op in code if START <= pc < END] == list(HOOK),
            "Unexpected New heading hook")

    def original_pc(pc):
        require(not START <= pc < END, "Original branch targets the New heading hook")
        return pc if pc < START else pc - (END - START)

    result = []
    for pc, instruction in code:
        if START <= pc < END:
            continue
        if instruction.startswith(("if-", "goto")):
            target = BRANCH_TARGET.search(instruction)
            require(target is not None, "Unexpected native heading branch syntax")
            instruction = instruction[:target.start(1)] + f"{original_pc(int(target[1], 16)):04x}"
        require(not instruction.startswith(("packed-switch", "sparse-switch", "fill-array-data")),
                "Unexpected native heading payload")
        result.append((original_pc(pc), instruction))
    return result


def verify_new_editorial_heading(build_tools, before, after):
    original_digest, original = dump(build_tools, before, {METHOD: {}})
    patched_digest, patched = dump(build_tools, after, {METHOD: {}})
    require(original_digest == patched_digest, "DEX changed outside the New heading method")
    contract, original_code = original[METHOD]
    patched_contract, patched_code = patched[METHOD]
    require(contract == patched_contract and original_code
            and sum(line.startswith("catches ") and line.endswith(": (none)") for line in contract) == 1,
            "New heading native method contract changed")
    require(normalize(original_code, {}) == remove_hook(patched_code), "Original New heading body changed")
