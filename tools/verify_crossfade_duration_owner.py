"""Verify the native Crossfade modifier hook and original duration/slider code."""
from verify_compose_owner import verify_pair

OWNER = "Ltv/applemusic/navigation/settings/SettingsListOwner;"
OBJECT = "Ljava/lang/Object;"
HOOKS = {
    ("LRb/g3;", "a", "(LO0/i;ILvi/f;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;ZLpi/l;Lz0/m;I)V"): {
        0x3F6: (6, (f"invoke-static {{v6, v3, v15}}, {OWNER}.decorateSlider:({OBJECT*3}){OBJECT}",
                   "move-result-object v6", "check-cast v6, LO0/i;")),
    },
}


def verify_crossfade_duration_owner(build_tools, original, patched):
    verify_pair(build_tools, original, patched, HOOKS)
