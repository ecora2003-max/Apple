"""Verify the original diagnostics scroll binding and unchanged other DEX code."""
from verify_compose_owner import verify_pair

OWNER = "Ltv/applemusic/navigation/settings/DiagnosticsReadingOwner;"
HOOKS = {
    ("Lcom/apple/android/music/settings2/fragment/DiagnosticsFragment;", "PageContent", "(Lz0/m;I)V"): {
        0x6F: (6, (
            f"invoke-static {{v1, v0, v4, v3}}, {OWNER}.decorate:"
            "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;",
            "move-result-object v1",
            "check-cast v1, LO0/i;",
        )),
    },
}


def verify_diagnostics_reading_owner(build_tools, original, patched):
    verify_pair(build_tools, original, patched, HOOKS)
