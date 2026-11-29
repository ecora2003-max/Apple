"""Verify the native DownloadedMusic preference producer hook."""
from pathlib import Path
import sys

from verify_baseline import require
from verify_compose_owner import dump
from verify_library_content_owner import normalize

FRAGMENT = "Lcom/apple/android/music/settings2/fragment/DownloadedMusicFragment;"
BRIDGE = "Ltv/applemusic/navigation/settings/SettingsListOwner;"
HOOKS = {
    (FRAGMENT, "PageContent", "(Lz0/m;I)V"): {
        0x1C6: (3, [(0, f"invoke-static {{v14, v0}}, {BRIDGE}.model:(Ljava/lang/Object;Ljava/lang/Object;)V")]),
    },
}


def verify_downloaded_music_owner(build_tools, original, patched):
    before, methods_before = dump(build_tools, original, HOOKS)
    after, methods_after = dump(build_tools, patched, HOOKS)
    require(before == after, "Changes outside the native downloaded music producer")
    for method, hooks in HOOKS.items():
        old_contract, old_code = methods_before[method]
        new_contract, new_code = methods_after[method]
        require(old_contract == new_contract
                and sum(line.startswith("catches ") and line.endswith(": (none)") for line in old_contract) == 1,
                f"Native downloaded music method contract changed: {method}")
        require(normalize(old_code, {}) == normalize(new_code, hooks),
                f"Original downloaded music instructions or branches changed: {method}")


if __name__ == "__main__":
    if len(sys.argv) != 4:
        sys.exit("Usage: verify_downloaded_music_owner.py BUILD_TOOLS ORIGINAL_DEX PATCHED_DEX")
    verify_downloaded_music_owner(*(Path(arg) for arg in sys.argv[1:]))
    print("Downloaded music model hooks and unchanged original DEX verified.")
