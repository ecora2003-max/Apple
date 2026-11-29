"""Verify exact editor/recent hooks and preserve every other DEX method including Atmos."""
import argparse
from pathlib import Path

from verify_baseline import require
from verify_compose_owner import dump, normalize

EDITOR = "Lcom/apple/android/music/search/fragments/viewpager/SearchActivityBaseFragment;"
RECENT = "Lcom/apple/android/music/search2/RecentlySearchedFragment;"
LAYOUT = EDITOR.replace(";", "$a;")
BRIDGE = "Ltv/applemusic/navigation/search/SearchEditorOwner;"
CREATE = "(Landroid/view/View;Landroid/os/Bundle;)V"
DESTROY = "()V"
LAYOUT_CHANGE = "(Landroid/view/View;IIIIIIII)V"
EDITOR_AUTO = (LAYOUT, "onLayoutChange", LAYOUT_CHANGE)
BACK = ("Landroidx/appcompat/widget/SearchView$SearchAutoComplete;", "onKeyPreIme",
        "(ILandroid/view/KeyEvent;)Z")
INSERTIONS = {
    (EDITOR, "onViewCreated", CREATE): {0x08: (3, (
        f"invoke-static {{v1, v2}}, {BRIDGE}.attach:(Ljava/lang/Object;Landroid/view/View;)V",
    ))},
    (RECENT, "onViewCreated", CREATE): {0xcc: (3, (
        f"invoke-static {{v3, v11, v9}}, {BRIDGE}.attachRecent:(Ljava/lang/Object;Landroid/view/View;Ljava/lang/Object;)V",
    ))},
    (EDITOR, "onDestroyView", DESTROY): {0: (3, (
        f"invoke-static {{v4}}, {BRIDGE}.detach:(Ljava/lang/Object;)V",
    ))},
    (RECENT, "onDestroyView", DESTROY): {0: (3, (
        f"invoke-static {{v3}}, {BRIDGE}.detachRecent:(Ljava/lang/Object;)V",
    ))},
}


def verify_search_editor(build_tools, original, patched):
    targets = dict(INSERTIONS)
    targets[EDITOR_AUTO] = {}
    original_digest, original_methods = dump(build_tools, Path(original), targets)
    patched_digest, patched_methods = dump(build_tools, Path(patched), targets)
    require(original_digest == patched_digest, "DEX changed outside editor/recent hooks (including Atmos)")
    for target, insertions in targets.items():
        original_contract, original_code = original_methods[target]
        patched_contract, patched_code = patched_methods[target]
        require(original_contract == patched_contract
                and sum(line.startswith("catches ") and line.endswith(": (none)")
                        for line in original_contract) == 1,
                f"Native method contract changed: {target}")
        if target == EDITOR_AUTO:
            before = "invoke-virtual {v1, v2}, Landroidx/appcompat/widget/SearchView;.setIconified:(Z)V"
            after = f"invoke-static {{v0, v1}}, {BRIDGE}.openAutomatically:(Ljava/lang/Object;Landroid/view/View;)V"
            require((0x2d, before) in original_code and (0x2d, after) in patched_code,
                    "Unexpected native automatic IME invoke")
            patched_code = [(pc, before if pc == 0x2d else op) for pc, op in patched_code]
        require(original_code and normalize(original_code, {}) == normalize(patched_code, insertions),
                f"Original instructions or branch targets changed: {target}")


def verify_search_editor_back(build_tools, original, patched):
    hooks = {0: (6, (
        f"invoke-static {{v2, v3, v4}}, {BRIDGE}.dispatchClosedImeBack:(Landroid/view/View;ILandroid/view/KeyEvent;)Z",
        "move-result v0", "if-nez v0, 0048 // +0044",
    )), 0x3e: (3, (
        f"invoke-static {{v2}}, {BRIDGE}.afterNativeImeBack:(Landroid/view/View;)V",
    ))}
    original_digest, original_methods = dump(build_tools, Path(original), {BACK: hooks})
    patched_digest, patched_methods = dump(build_tools, Path(patched), {BACK: hooks})
    require(original_digest == patched_digest, "DEX changed outside the original native pre-IME handler")
    original_contract, original_code = original_methods[BACK]
    patched_contract, patched_code = patched_methods[BACK]
    require(original_contract == patched_contract and "catches       : (none)" in original_contract,
            "Native Back register/signature/catch contract changed")
    require((0x3f, "invoke-super {v2, v3, v4}, Landroid/view/View;.onKeyPreIme:(ILandroid/view/KeyEvent;)Z")
            in original_code, "Unexpected original pre-IME delegate")
    require(normalize(original_code, {}) == normalize(patched_code, hooks),
            "Original pre-IME instructions or branch targets changed")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--dexdump", required=True, type=Path)
    parser.add_argument("original", type=Path)
    parser.add_argument("patched", type=Path)
    parser.add_argument("--back", nargs=2, type=Path, metavar=("MAIN_ORIGINAL", "MAIN_PATCHED"))
    args = parser.parse_args()
    if args.dexdump.name != "dexdump" or not args.dexdump.is_file():
        parser.error("--dexdump must identify the Android build-tools dexdump executable")
    verify_search_editor(args.dexdump.parent, args.original, args.patched)
    print("Search editor/recent hooks and unchanged surrounding DEX verified")
    if args.back:
        verify_search_editor_back(args.dexdump.parent, *args.back)
        print("Scoped native pre-IME Back hooks and unchanged surrounding DEX verified")
