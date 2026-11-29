"""Verify the pinned Radio featured action producer and native click wrapper."""

from verify_compose_owner import verify_pair

BRIDGE = "Ltv/applemusic/navigation/feed/RadioFeaturedOwner;"
INVOKE = "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"
HOOKS = {
    ("Loa/u;", "invoke", INVOKE): {
        0x142: (3, (f"invoke-static {{v0, v5}}, {BRIDGE}.tag:(Ljava/lang/Object;Ljava/lang/Object;)V",)),
    },
    ("LUb/F;", "a", "(LO0/i$a;Ljava/lang/String;ZLpi/a;Lz0/m;I)V"): {
        0x8C: (6, (f"invoke-static {{v11, v4, v15, v9}}, {BRIDGE}.decorate:"
                    "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;",
                    "move-result-object v11", "check-cast v11, LO0/i;")),
    },
}


def verify_radio_featured_owner(build_tools, original, patched):
    verify_pair(build_tools, original, patched, HOOKS)
