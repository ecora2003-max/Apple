"""Verify the original New card action and all DEX outside the focus capture call."""

from verify_compose_owner import verify_pair

METHOD = ("LO9/d;", "invoke", "()Ljava/lang/Object;")
OWNER = "Ltv/applemusic/navigation/feed/NewEditorialShelfOwner;"
HOOKS = {METHOD: {0: (3, (f"invoke-static {{v3}}, {OWNER}.beforeCardAction:(Ljava/lang/Object;)V",))}}


def verify_new_feed_return(build_tools, original, patched):
    verify_pair(build_tools, original, patched, HOOKS)
