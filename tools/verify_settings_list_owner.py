"""Verify the native Settings LazyColumn model and row hooks against the prior DEX."""
from verify_compose_owner import verify_pair

OWNER = "Ltv/applemusic/navigation/settings/SettingsListOwner;"
OBJECT = "Ljava/lang/Object;"
PAGE = "Lcom/apple/android/music/settings2/fragment/"
HOOK_PAGE = "PageContent", "(Lz0/m;I)V"
HOOKS = {
    (PAGE + "SettingsFragment;", *HOOK_PAGE): {
        0x183: (3, (f"invoke-static {{v0, v1}}, {OWNER}.model:({OBJECT*2})V",)),
    },
    (PAGE + "CrossfadeSettingsFragment;", *HOOK_PAGE): {
        0x000: (1, ("move-object v12, v13",)),
        0x05B: (3, (f"invoke-static {{v12, v1}}, {OWNER}.model:({OBJECT*2})V",)),
    },
    ("LRb/m2;", "a", "(Ljava/util/List;Lja/E0;LO0/i;LO2/e;Ljava/lang/String;FLjava/util/List;LH0/h;LH0/h;Lz0/m;II)V"): {
        0x1A3: (3, (f"invoke-static {{v3, v13, v9}}, {OWNER}.bind:({OBJECT*3})V",)),
    },
    ("LRb/r2;", "a", "(Lcom/apple/android/music/settings2/model/b$b;LO2/e;Lja/E0;LO0/i;Lz0/m;II)V"): {
        0x095: (6, (f"invoke-static {{v7, v1, v12}}, {OWNER}.decorate:({OBJECT*3}){OBJECT}",
                   "move-result-object v7", "check-cast v7, LO0/i;")),
    },
}


def verify_settings_list_owner(build_tools, original, patched):
    verify_pair(build_tools, original, patched, HOOKS)
