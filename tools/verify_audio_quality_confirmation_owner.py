"""Verify native Compose warning window and original TextButton focus hooks."""
from verify_compose_owner import verify_pair

OWNER = "Ltv/applemusic/navigation/settings/AudioQualityConfirmationOwner;"
WINDOW_HOOKS = {
    ("LS1/j;", "a", "(Lpi/a;LS1/G;LH0/h;Lz0/m;I)V"): {
        0xB1: (3, (f"invoke-static {{v0}}, {OWNER}.opening:(Landroid/app/Dialog;)V",)),
    },
}
BUTTON_HOOKS = {
    ("LZb/b;", "a", "(Ljava/lang/String;Lpi/a;LO0/i;JLz1/X;Lz0/m;II)V"): {
        0xDE: (6, (
            f"invoke-static {{v3, v2, v9}}, {OWNER}.decorate:"
            "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;",
            "move-result-object v3",
            "check-cast v3, LO0/i;",
        )),
    },
}


def verify_audio_quality_confirmation_window(build_tools, original, patched):
    verify_pair(build_tools, original, patched, WINDOW_HOOKS)


def verify_audio_quality_confirmation_button(build_tools, original, patched):
    verify_pair(build_tools, original, patched, BUTTON_HOOKS)
