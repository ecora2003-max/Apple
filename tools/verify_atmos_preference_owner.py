"""Verify the sole Atmos preference UI lifecycle hook and unchanged remaining DEX."""
from verify_compose_owner import verify_pair

OWNER = "Ltv/applemusic/navigation/settings/AtmosPreferenceOwner;"
HOOKS = {
    ("Lcom/apple/android/music/settings/fragment/BasePreferenceFragment;",
     "onViewCreated", "(Landroid/view/View;Landroid/os/Bundle;)V"): {
        0x08: (3, (f"invoke-static {{v4, v5}}, {OWNER}.attach:(Ljava/lang/Object;Landroid/view/View;)V",)),
    },
}


def verify_atmos_preference_owner(build_tools, original, patched):
    verify_pair(build_tools, original, patched, HOOKS)
