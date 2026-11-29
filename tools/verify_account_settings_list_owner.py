"""Verify only the actual account/restrictions list-producer hooks change."""
from verify_compose_owner import verify_pair

BRIDGE = "Ltv/applemusic/navigation/settings/SettingsListOwner;"
MODEL = f"{BRIDGE}.model:(Ljava/lang/Object;Ljava/lang/Object;)V"
FRAGMENT = "Lcom/apple/android/music/settings2/fragment/"
PAGE = "PageContent", "(Lz0/m;I)V"
HOOKS = {
    (FRAGMENT + "AccountSettingsFragment;", *PAGE): {
        0x113: (3, (f"invoke-static {{v0, v1}}, {MODEL}",)),
    },
    (FRAGMENT + "RestrictionsSettingsFragment;", *PAGE): {
        0x062: (3, (f"invoke-static {{v12, v0}}, {MODEL}",)),
    },
}


def verify_account_settings_list_owner(build_tools, original, patched):
    verify_pair(build_tools, original, patched, HOOKS)
