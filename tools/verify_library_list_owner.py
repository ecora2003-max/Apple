"""Verify ordinary Library list hooks and the unchanged native classes2 DEX."""
from pathlib import Path
import sys

from verify_baseline import require
from verify_compose_owner import dump
from verify_library_content_owner import normalize

BRIDGE = "Ltv/applemusic/navigation/library/LibraryListOwner;"
LIBRARY = "Lcom/apple/android/music/library/fragments/"
DETAILS = LIBRARY + "LibraryDetailsPageFragment;"
RECENT = LIBRARY + "LibraryRecentlyAddedFragment;"
CREATED = "(Landroid/view/View;Landroid/os/Bundle;)V"
HOLDER = "Landroidx/recyclerview/widget/RecyclerView$D;"
OBJECT = "Ljava/lang/Object;"


def hook(pc, target, arguments, registers):
    return {pc: (3, [(0, f"invoke-static {{{registers}}}, {BRIDGE}.{target}:({arguments})V")])}


HOOKS = {
    (DETAILS, "onViewCreated", CREATED): hook(3, "attach", OBJECT, "v3"),
    (RECENT, "onViewCreated", CREATED): hook(3, "attach", OBJECT, "v0"),
    (DETAILS, "onDestroyView", "()V"): hook(0, "detach", OBJECT, "v3"),
    (RECENT, "onDestroyView", "()V"): hook(0, "detach", OBJECT, "v3"),
    ("LZ6/d;", "l", f"({HOLDER}I)V"): hook(5, "bound", OBJECT * 2 + "I", "v0, v1, v2"),
    ("LZ6/d;", "A", "(LZ6/f;)V"): hook(0xE, "changed", OBJECT, "v1"),
    ("LZ6/d;", "s", f"({HOLDER})V"): hook(0, "recycled", OBJECT * 2, "v1, v2"),
}


def verify_library_list_owner(build_tools, original, patched):
    old_digest, original_methods = dump(build_tools, original, HOOKS)
    new_digest, patched_methods = dump(build_tools, patched, HOOKS)
    require(old_digest == new_digest, "Changes outside the pinned Library list methods")
    for method, hooks in HOOKS.items():
        old_contract, old_code = original_methods[method]
        new_contract, new_code = patched_methods[method]
        require(old_contract == new_contract
                and sum(line.startswith("catches ") and line.endswith(": (none)") for line in old_contract) == 1,
                f"Unexpected Library list method contract: {method}")
        require(normalize(old_code, {}) == normalize(new_code, hooks),
                f"Original Library list instructions or branches changed: {method}")


if __name__ == "__main__":
    if len(sys.argv) != 4:
        sys.exit("Usage: verify_library_list_owner.py BUILD_TOOLS ORIGINAL_DEX PATCHED_DEX")
    verify_library_list_owner(*(Path(arg) for arg in sys.argv[1:]))
    print("Library list hooks and unchanged native instructions verified.")
