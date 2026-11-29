"""Verify the pinned native playlist picker lifecycle hooks."""
from pathlib import Path
import sys

from verify_baseline import require
from verify_compose_owner import dump
from verify_library_content_owner import normalize

FRAGMENT = "Lcom/apple/android/music/collection/mediaapi/fragment/SelectPlaylistFragment;"
BRIDGE = "Ltv/applemusic/navigation/library/SelectPlaylistOwner;"
HOOKS = {
    (FRAGMENT, "onViewCreated", "(Landroid/view/View;Landroid/os/Bundle;)V"): {
        8: (3, [(0, f"invoke-static {{v3, v4}}, {BRIDGE}.created:(Ljava/lang/Object;Landroid/view/View;)V")]),
    },
    (FRAGMENT, "onDestroyView", "()V"): {
        0: (3, [(0, f"invoke-static {{v2}}, {BRIDGE}.detach:(Ljava/lang/Object;)V")]),
    },
}


def verify_select_playlist_owner(build_tools, original, patched):
    before, methods_before = dump(build_tools, original, HOOKS)
    after, methods_after = dump(build_tools, patched, HOOKS)
    require(before == after, "Changes outside the native playlist picker lifecycle")
    for method, hooks in HOOKS.items():
        old_contract, old_code = methods_before[method]
        new_contract, new_code = methods_after[method]
        require(old_contract == new_contract
                and sum(line.startswith("catches ") and line.endswith(": (none)") for line in old_contract) == 1,
                f"Native playlist picker method contract changed: {method}")
        require(normalize(old_code, {}) == normalize(new_code, hooks),
                f"Original playlist picker instructions or branches changed: {method}")


if __name__ == "__main__":
    if len(sys.argv) != 4:
        sys.exit("Usage: verify_select_playlist_owner.py BUILD_TOOLS ORIGINAL_DEX PATCHED_DEX")
    verify_select_playlist_owner(*(Path(arg) for arg in sys.argv[1:]))
    print("Select playlist lifecycle hooks and unchanged original DEX verified.")
