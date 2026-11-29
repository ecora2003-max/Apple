"""Verify the original playlist title, keyboard renderer, and Back instructions."""
from verify_baseline import require
from verify_compose_owner import BRANCH_TARGET, dump, normalize, verify_pair

OWNER = "Ltv/applemusic/navigation/library/PlaylistTitleOwner;"
FRAGMENT = "Lcom/apple/android/music/collection/mediaapi/fragment/PlaylistEditFragment;"
BACK = (FRAGMENT, "onBackPressed", "()Z")
TITLE = {
    ("Lw7/w;", "c", "(LH0/h;ILpi/l;LH0/h;Lpi/l;ZLz0/m;I)V"): {
        0x170: (6, (f"invoke-static {{v5, v3, v0}}, {OWNER}.modifier:"
                    "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;",
                    "move-result-object v5", "check-cast v5, LO0/i;")),
    },
    BACK: {},
}
EDITOR = {
    ("LWb/n;", "invoke", "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"): {
        0x150: (4, (f"invoke-static {{v1, v3}}, {OWNER}.editingEnabled:(Ljava/lang/Object;Z)Z",
                    "move-result v3")),
    },
}


def strip_pending_back(code):
    expected = [
        (0, f"invoke-static {{v6}}, {OWNER}.pendingBack:(Ljava/lang/Object;)Z"),
        (3, "move-result v0"),
        (4, "if-eqz v0, 0007 // +0003"),
        (6, "return v0"),
    ]
    require(code[:4] == expected, "Unexpected playlist title Back guard")
    remaining = []
    for pc, instruction in code[4:]:
        if instruction.startswith(("if-", "goto")):
            target = BRANCH_TARGET.search(instruction)
            require(target is not None and int(target[1], 16) >= 7, "Invalid original playlist Back target")
            instruction = instruction[:target.start(1)] + f"{int(target[1], 16) - 7:04x}"
        require(not instruction.startswith(("packed-switch", "sparse-switch", "fill-array-data")),
                "Unexpected original playlist Back payload")
        remaining.append((pc - 7, instruction))
    return remaining


def verify_playlist_title_owner(build_tools, original, patched):
    original_digest, original_methods = dump(build_tools, original, TITLE)
    patched_digest, patched_methods = dump(build_tools, patched, TITLE)
    require(original_digest == patched_digest, "DEX changed outside pinned playlist title/Back methods")
    for method, hooks in TITLE.items():
        original_contract, original_code = original_methods[method]
        patched_contract, patched_code = patched_methods[method]
        require(original_contract == patched_contract and "catches       : (none)" in original_contract,
                f"Unexpected playlist title access/register/catch contract in {method}")
        retained = strip_pending_back(patched_code) if method == BACK else normalize(patched_code, hooks)
        require(original_code and normalize(original_code, {}) == retained,
                f"Original playlist title instructions or branch targets changed in {method}")


def verify_playlist_title_editor(build_tools, original, patched):
    verify_pair(build_tools, original, patched, EDITOR)
