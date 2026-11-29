"""Check native Library hint request, response and adapter hooks in the pinned DEX."""
import argparse
from pathlib import Path

from verify_compose_owner import verify_pair

FRAGMENT = "Lcom/apple/android/music/search/fragments/viewpager/Search2LibraryFragment;"
MODEL = "Lcom/apple/android/music/search/Search2PageResultsViewModel;"
OWNER = "Ltv/applemusic/navigation/search/SearchLibraryHintOwner;"


def hook(pc, registers, method):
    return {pc: (3, (f"invoke-static {{{registers}}}, {OWNER}.{method}",))}


HOOKS = {
    (FRAGMENT, "onViewCreated", "(Landroid/view/View;Landroid/os/Bundle;)V"):
        hook(0xe6, "v6, v0, v7", "attach:(Ljava/lang/Object;Landroid/view/View;Ljava/lang/Object;)V"),
    (FRAGMENT, "onDestroyView", "()V"):
        hook(0, "v3", "detach:(Ljava/lang/Object;)V"),
    (MODEL, "performSearch", "(Ljava/lang/String;LCa/a$a;)V"):
        hook(0x42, "v7, v8, v9", "requestStarted:(Ljava/lang/Object;Ljava/lang/String;Ljava/lang/Object;)V"),
    (MODEL, "notifyResults", "(Lcom/apple/android/music/mediaapi/repository/MediaApiSearchResultsResponse;)V"):
        hook(0x9b, "v5, v6, v4", "responsePublished:(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V"),
}


def verify_search_library_hints(build_tools, prior, next_dex):
    verify_pair(build_tools, Path(prior), Path(next_dex), HOOKS)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--build-tools", required=True, type=Path)
    parser.add_argument("prior", type=Path)
    parser.add_argument("patched", type=Path)
    args = parser.parse_args()
    verify_search_library_hints(args.build_tools, args.prior, args.patched)
    print("Native Library hint hooks and unchanged surrounding DEX verified")
