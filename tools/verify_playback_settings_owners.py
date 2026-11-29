"""Verify playback preference producers and preserve every other original DEX instruction."""
from verify_compose_owner import verify_pair

FRAGMENT = "Lcom/apple/android/music/settings2/fragment/"
BRIDGE = "Ltv/applemusic/navigation/settings/"
MODEL = f"{BRIDGE}SettingsListOwner;.model:(Ljava/lang/Object;Ljava/lang/Object;)V"
AUDIO = f"{BRIDGE}PreferenceOptionOwner;.audioQualityModel:(" + "Ljava/lang/Object;" * 4 + ")V"
PAGE = "PageContent", "(Lz0/m;I)V"
INVOKE = "invoke", "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"

HOOKS = {
    (FRAGMENT + "AudioQualitySettingsFragment;", *PAGE): {
        0x87: (3, (f"invoke-static {{v12, v0}}, {MODEL}",)),
    },
    (FRAGMENT + "CellularDataSettingsFragment;", *PAGE): {
        0x76: (3, (f"invoke-static {{v12, v0}}, {MODEL}",)),
    },
    (FRAGMENT + "NotificationsSettingsFragment;", *PAGE): {
        0x74: (3, (f"invoke-static {{v12, v0}}, {MODEL}",)),
    },
    (FRAGMENT + "MotionSettingsFragment;", *PAGE): {
        0x06: (1, ("move-object v12, v13",)),
        0x20: (3, (f"invoke-static {{v12, v1}}, {MODEL}",)),
    },
    (FRAGMENT + "AudioQualityOptionsSettingsFragment$b;", *INVOKE): {
        0xc5: (3, (f"invoke-static {{v5, v8, v2, v6}}, {AUDIO}",)),
    },
}


def verify_playback_settings_owners(build_tools, original, patched):
    verify_pair(build_tools, original, patched, HOOKS)
