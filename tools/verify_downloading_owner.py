"""Verify the pinned native download dialog lifecycle hooks."""
from pathlib import Path
import sys

from verify_baseline import require
from verify_compose_owner import dump
from verify_library_content_owner import normalize

FRAGMENT = "Lcom/apple/android/music/download/fragment/DownloadingFragment;"
BRIDGE = "Ltv/applemusic/navigation/library/DownloadingOwner;"
HOOKS = {
    (FRAGMENT, "loadDownloadingData", "()V"): {
        0x20: (3, [(0, f"invoke-static {{v5, v2, v3}}, {BRIDGE}.attached:(Ljava/lang/Object;Landroid/view/View;Ljava/lang/Object;)V")]),
    },
    (FRAGMENT, "onDestroyView", "()V"): {
        0: (3, [(0, f"invoke-static {{v2}}, {BRIDGE}.detach:(Ljava/lang/Object;)V")]),
    },
}


def verify_downloading_owner(build_tools, original, patched):
    before, methods_before = dump(build_tools, original, HOOKS)
    after, methods_after = dump(build_tools, patched, HOOKS)
    require(before == after, "Changes outside the native download dialog lifecycle")
    for method, hooks in HOOKS.items():
        old_contract, old_code = methods_before[method]
        new_contract, new_code = methods_after[method]
        require(old_contract == new_contract
                and sum(line.startswith("catches ") and line.endswith(": (none)") for line in old_contract) == 1,
                f"Native download dialog method contract changed: {method}")
        require(normalize(old_code, {}) == normalize(new_code, hooks),
                f"Original download dialog instructions or branches changed: {method}")


if __name__ == "__main__":
    if len(sys.argv) != 4:
        sys.exit("Usage: verify_downloading_owner.py BUILD_TOOLS ORIGINAL_DEX PATCHED_DEX")
    verify_downloading_owner(*(Path(arg) for arg in sys.argv[1:]))
    print("Download dialog lifecycle hooks and unchanged original DEX verified.")
