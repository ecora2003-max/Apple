"""Verify the native schedule grid callback registration in unchanged classes3."""

from verify_compose_owner import verify_pair

OWNER = "Ltv/applemusic/navigation/feed/RadioScheduleOwner;"
METHOD = ("Loa/i;", "invoke", "(Ljava/lang/Object;)Ljava/lang/Object;")
HOOKS = {METHOD: {0x38: (3, (f"invoke-static {{v10, v6}}, {OWNER}.gridClick:(Ljava/lang/Object;Ljava/lang/Object;)V",))}}


def verify_radio_schedule_grid(build_tools, original, patched):
    verify_pair(build_tools, original, patched, HOOKS)
