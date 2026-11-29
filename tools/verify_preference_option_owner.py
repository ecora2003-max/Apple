"""Verify native preference producer/selectable hooks and complete other DEX code."""
from verify_compose_owner import verify_pair

BRIDGE = "Ltv/applemusic/navigation/settings/PreferenceOptionOwner;"
OBJECT = "Ljava/lang/Object;"
HOOKS = {
    ("Lcom/apple/android/music/settings2/fragment/ListPreferenceFragment$a;", "invoke", "(" + OBJECT*3 + ")" + OBJECT): {
        0xC1: (3, (f"invoke-static {{v5, v3}}, {BRIDGE}.model:({OBJECT*2})V",)),
    },
    ("LRb/z2;", "a", "(Ljava/util/List;Ljava/io/Serializable;Lpi/l;Lz0/m;I)V"): {
        0x136: (6, (f"invoke-static {{v13, v9, v12, v11, v2}}, {BRIDGE}.decorate:({OBJECT*5}){OBJECT}",
                   "move-result-object v13", "check-cast v13, LO0/i;")),
    },
}

def verify_preference_option_owner(build_tools, original, patched):
    verify_pair(build_tools, original, patched, HOOKS)
