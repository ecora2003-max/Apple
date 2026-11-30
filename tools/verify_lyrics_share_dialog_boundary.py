"""Verify the single Lyrics Share root observer and the preserved native method body."""

from verify_compose_owner import verify_pair

FRAGMENT = "Lcom/apple/android/music/common/actionsheet/lyrics/ShareLyricsActionSheetFragment;"
CREATE = "(Landroid/view/LayoutInflater;Landroid/view/ViewGroup;Landroid/os/Bundle;)Landroid/view/View;"
BRIDGE = "Ltv/applemusic/navigation/player/LyricsShareDialogBoundary;"
HOOKS = {
    (FRAGMENT, "onCreateView", CREATE): {
        0x244: (3, (f"invoke-static {{v0, v1}}, {BRIDGE}.attach:(Ljava/lang/Object;Landroid/view/View;)V",))
    }
}


def verify_lyrics_share_dialog_boundary(build_tools, original, patched):
    verify_pair(build_tools, original, patched, HOOKS)
