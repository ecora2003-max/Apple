"""Verify both pinned Library edit toolbar hooks and all unchanged DEX code."""

from verify_compose_owner import bridge, verify_pair

TOOLBAR = ("Lcom/apple/android/music/library3/LibraryComposeContentFragment;", "v1", "(Ljava/util/List;Lz0/m;I)V")
HOOKS = {TOOLBAR: {pc: bridge("v0, v10", "libraryEditDone", "OO") for pc in (0x193, 0x1EF)}}


def verify_library_edit_done_owner(build_tools, original, patched):
    verify_pair(build_tools, original, patched, HOOKS)
