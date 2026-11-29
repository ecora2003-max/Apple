"""Verify pinned New/Radio Retry render and actual model hooks."""

from verify_compose_owner import verify_pair

BRIDGE = "Ltv/applemusic/navigation/feed/FeedRetryOwner;"
INVOKE = "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"
MODEL = (3, (f"invoke-static {{v10, v0, v5}}, {BRIDGE}.model:(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V",))

NEW_HOOKS = {
    ("Lcom/apple/android/music/newtab/NewTabFragment$a;", "invoke", INVOKE): {0x102: MODEL},
}

RADIO_HOOKS = {
    ("Lcom/apple/android/music/radio3/RadioFragment$a;", "invoke", INVOKE): {0x103: MODEL},
    ("LRb/c1;", "a", "(LO0/i;Ljava/lang/String;Ljava/lang/String;Lpi/a;Lz0/m;I)V"): {
        0x221: (6, (f"invoke-static {{v3, v2, v12}}, {BRIDGE}.decorate:"
                    "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;",
                    "move-result-object v3", "check-cast v3, LO0/i;")),
    },
}


def verify_feed_retry_owner(build_tools, input2, output2, input3, output3):
    verify_pair(build_tools, input2, output2, NEW_HOOKS)
    verify_pair(build_tools, input3, output3, RADIO_HOOKS)
