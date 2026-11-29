"""Verify the SDK linked-app list hook and preserve native selection and revocation callbacks."""
from verify_compose_owner import verify_pair

OWNER = "Ltv/applemusic/navigation/settings/SettingsListOwner;"
HOOKS = {
    ("Lcom/apple/android/music/settings2/fragment/SDKLinkedAppsSettingsFragment;",
     "PageContent", "(Lz0/m;I)V"): {
        0xAA: (3, (f"invoke-static {{v2, v8}}, {OWNER}.model:(Ljava/lang/Object;Ljava/lang/Object;)V",)),
    },
}


def verify_linked_apps_settings_owner(build_tools, original, patched):
    verify_pair(build_tools, original, patched, HOOKS)
