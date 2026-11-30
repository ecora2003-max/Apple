"""Verify the native Cover description callback, permission, and Back insertion."""
from verify_baseline import require
from verify_compose_owner import BRANCH_TARGET, dump, normalize

OWNER = "Ltv/applemusic/navigation/library/PlaylistTitleOwner;"
FRAGMENT = "Lcom/apple/android/music/collection/mediaapi/fragment/PlaylistEditCoverFragment;"
DESCRIPTION = (FRAGMENT, "v1", "(LO0/i;Ljava/lang/String;Lpi/l;Lz0/m;I)V")
BACK = (FRAGMENT, "onBackPressed", "()Z")
FIELD_ARGS = ", ".join(f"v{register}" for register in range(19))
FIELD_CALL = (
    f"invoke-static/range {{{FIELD_ARGS}}}, LWb/o;.a:"
    "(LO0/i;Ljava/lang/String;Lpi/l;Lz1/X;ILjava/lang/String;LH0/h;ZZZIILpi/a;Lpi/p;Lw0/s5;Lz0/m;III)V"
)
DESCRIPTION_SPAN = {
    0x00: "move-object/from16 v19, v40",
    0x02: "move-object/from16 v20, v0",
    0x04: "move-object/from16 v21, v2",
    0x06: "move-object/from16 v22, v15",
    0x08: "move/from16 v23, v7",
    0x0A: (f"invoke-static/range {{v19, v20, v21, v22, v23}}, {OWNER}.descriptionModifier:"
           "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Z)Ljava/lang/Object;"),
    0x0D: "move-result-object v0",
    0x0E: "check-cast v0, LO0/i;",
}
BACK_SPAN = {
    0: f"invoke-static {{v1}}, {OWNER}.pendingBack:(Ljava/lang/Object;)Z",
    3: "move-result v0",
    4: "if-eqz v0, 0007 // +0003",
    6: "return v0",
}


def strip_insertion(code, start, units, expected):
    end = start + units
    require({pc - start: op for pc, op in code if start <= pc < end} == expected,
            "Unexpected playlist Cover insertion")

    def original_pc(pc):
        require(pc < start or pc >= end, "A stock Cover branch targets the inserted code")
        return pc if pc < start else pc - units

    retained = []
    for pc, instruction in code:
        if start <= pc < end:
            continue
        if instruction.startswith(("if-", "goto")):
            target = BRANCH_TARGET.search(instruction)
            require(target is not None, "Invalid playlist Cover branch syntax")
            instruction = instruction[:target.start(1)] + f"{original_pc(int(target[1], 16)):04x}"
        require(not instruction.startswith(("packed-switch", "sparse-switch", "fill-array-data")),
                "Unexpected original playlist Cover payload")
        retained.append((original_pc(pc), instruction))
    return retained


def verify_playlist_description_owner(build_tools, original, patched):
    targets = {DESCRIPTION: (0x23F, 16, DESCRIPTION_SPAN), BACK: (0, 7, BACK_SPAN)}
    original_digest, original_methods = dump(build_tools, original, targets)
    patched_digest, patched_methods = dump(build_tools, patched, targets)
    require(original_digest == patched_digest, "DEX changed outside the playlist Cover description and Back")
    description = dict(original_methods[DESCRIPTION][1])
    require(description.get(0x219) == "const/4 v2, #int 1 // #1"
            and description.get(0x21A) == "invoke-direct {v11, v7, v2}, LS/u0;.<init>:(Lpi/l;I)V"
            and description.get(0x220) == "move-object v2, v11"
            and description.get(0x236) == "move v7, v10"
            and description.get(0x23F) == FIELD_CALL,
            "Unexpected native description callback, permission, or renderer")
    for method, (pc, units, instructions) in targets.items():
        original_contract, original_code = original_methods[method]
        patched_contract, patched_code = patched_methods[method]
        require(original_contract == patched_contract and "catches       : (none)" in original_contract,
                f"Unexpected playlist Cover access/register/catch contract in {method}")
        require(original_code and normalize(original_code, {}) == strip_insertion(patched_code, pc, units, instructions),
                f"Original playlist Cover instructions or branch targets changed in {method}")
