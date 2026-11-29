"""Verify the timed lyrics wrapper and its narrow automatic-positioning gate."""

import argparse
from pathlib import Path

from verify_baseline import require
from verify_compose_owner import BRANCH_TARGET, dump

PREFIX = "Lcom/apple/android/music/player/fragment/"
LYRICS = PREFIX + "PlayerLyricsViewFragment;"
FOLLOW = PREFIX + "K;"
BRIDGE = "Ltv/applemusic/navigation/player/LyricsPanelOwner;"


def hook(address, args, descriptor):
    return address, 3, {0: f"invoke-static {{{args}}}, {BRIDGE}.{descriptor}"}


HOOKS = {
    (LYRICS, "onCreateView", "(Landroid/view/LayoutInflater;Landroid/view/ViewGroup;Landroid/os/Bundle;)Landroid/view/View;"):
        (0x37A, 7, {
            0: f"iget-object v1, v0, {LYRICS}.l0:Lq8/X4;",
            2: "iget-object v1, v1, Landroidx/databinding/ViewDataBinding;.d:Landroid/view/View;",
            4: f"invoke-static {{v0, v1}}, {BRIDGE}.attach:(Ljava/lang/Object;Landroid/view/View;)V",
        }),
    (LYRICS, "onDestroyView", "()V"):
        hook(0, "v3", "detach:(Ljava/lang/Object;)V"),
    (LYRICS, "onHiddenChanged", "(Z)V"):
        hook(3, "v4, v5", "hidden:(Ljava/lang/Object;Z)V"),
    (LYRICS, "onBottomSheetSlide", "(F)V"):
        hook(0, "v1", "sheetChanged:(Ljava/lang/Object;)V"),
    (FOLLOW, "b", "(II)V"):
        (0x71, 6, {
            0: f"invoke-static {{v7}}, {BRIDGE}.followsPlayback:(Ljava/lang/Object;)Z",
            3: "move-result v6",
            4: "if-eqz v6, 007a // +0005",
        }),
}


def normalize(instructions, method, patched):
    start, size, expected = HOOKS[method]
    if patched:
        actual = {pc - start: op for pc, op in instructions if start <= pc < start + size}
        require(actual == expected, f"Unexpected native lyrics hook: {method}")

    def relocate(pc):
        if not patched or pc < start:
            return pc
        require(pc >= start + size, "Original lyrics branch jumps into the inserted hook")
        return pc - size

    output = []
    for pc, op in instructions:
        if patched and start <= pc < start + size:
            continue
        if op.startswith(("if-", "goto")):
            branch = BRANCH_TARGET.search(op)
            require(branch is not None, "Unexpected native lyrics branch syntax")
            op = op[:branch.start(1)] + f"{relocate(int(branch[1], 16)):04x}"
        require(not op.startswith(("packed-switch", "sparse-switch", "fill-array-data")),
                "Unexpected native lyrics code payload")
        output.append((relocate(pc), op))
    return output


def verify_lyrics_panel_owner(build_tools, original, patched):
    original_outside, before = dump(build_tools, original, HOOKS)
    patched_outside, after = dump(build_tools, patched, HOOKS)
    require(original_outside == patched_outside, "Changed DEX beyond pinned lyrics owner methods")
    for method in HOOKS:
        original_contract, original_code = before[method]
        new_contract, new_code = after[method]
        require(original_contract == new_contract and any(
            line.startswith("catches ") and line.endswith(": (none)") for line in original_contract),
            f"Changed original lyrics method or exception boundary: {method}")
        require(original_code and normalize(original_code, method, False) == normalize(new_code, method, True),
                f"Changed original lyrics instructions or branches: {method}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("original", type=Path)
    parser.add_argument("patched", type=Path)
    parser.add_argument("--build-tools", type=Path, required=True)
    args = parser.parse_args()
    verify_lyrics_panel_owner(args.build_tools, args.original, args.patched)
    print("Lyrics panel DEX owner checks passed.")
