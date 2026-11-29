"""Verify the selected download destination list hook and preserve the native action chain."""
from verify_compose_owner import verify_pair

OWNER = "Ltv/applemusic/navigation/settings/SettingsListOwner;"
HOOKS = {
    ("Lcom/apple/android/music/settings2/fragment/DownloadLocationSettingsFragment;",
     "PageContent", "(Lz0/m;I)V"): {
        0x80: (3, (f"invoke-static {{v0, v1}}, {OWNER}.model:(Ljava/lang/Object;Ljava/lang/Object;)V",)),
    },
}


def verify_download_location_preference_owner(build_tools, original, patched):
    verify_pair(build_tools, original, patched, HOOKS)
