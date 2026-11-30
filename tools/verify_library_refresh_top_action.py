"""Check both U22 refresh substitutions, normalized branches and the untouched DEX."""
import argparse
from pathlib import Path

from verify_baseline import require
from verify_compose_owner import dump, normalize

LIB = "Lcom/apple/android/music/library3/LibraryComposeContentFragment;"
TOP = "Ltv/applemusic/navigation/compose/PinnedTopComposeOwner;"
OBJ = "Ljava/lang/Object;"
LIST = "Ljava/util/List;"
MENU = (LIB, "v1", "(Ljava/util/List;Lz0/m;I)V")
BODY = (LIB, "w1", "(Lz0/m;I)V")
OLD = f"invoke-static {{v0, v7}}, Ltv/applemusic/navigation/library/LibraryRefreshAction;.append:({OBJ}{LIST}){LIST}"
NEW = f"invoke-static {{v0, v4, v6, v8, v7}}, {TOP}.libraryRefresh:({OBJ * 4}{LIST}){LIST}"
HOOKS = {MENU: {}, BODY: {0x3dd: (6, (
    f"invoke-static {{v3, v7, v8}}, {TOP}.libraryPullModifier:({OBJ * 3}){OBJ}",
    "move-result-object v7", "check-cast v7, LO0/i;")),
    0x59d: (6, (f"invoke-static {{v0}}, {TOP}.libraryContentIndicator:({OBJ})Z",
                 "move-result v1", "if-eqz v1, 05ac // +0005"))}}


def verify_library_refresh_top_action(build_tools, before, after):
    original_digest, original = dump(build_tools, before, HOOKS)
    patched_digest, patched = dump(build_tools, after, HOOKS)
    require(original_digest == patched_digest, "Unexpected change outside the two Library refresh methods")
    for method, hooks in HOOKS.items():
        before_contract, before_code = original[method]
        after_contract, after_code = patched[method]
        require(before_contract == after_contract, "Library access, registers or catch ranges changed")
        expected = normalize(before_code, {})
        actual = normalize(after_code, hooks)
        if method == MENU:
            require((0x41b, OLD) in expected, "Library input lacks the verified overflow insertion")
            expected = [(pc, NEW if pc == 0x41b else op) for pc, op in expected]
        require(actual == expected, "Library refresh instructions or original branch targets changed")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("build_tools", "before", "after"):
        parser.add_argument(name, type=Path)
    args = parser.parse_args()
    verify_library_refresh_top_action(args.build_tools, args.before, args.after)
