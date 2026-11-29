"""Verify exact native query and cloud-pager hooks against the input classes3.dex."""
import argparse
from pathlib import Path

from verify_compose_owner import verify_pair

SEARCH = "Lcom/apple/android/music/search/fragments/viewpager/"
PAGER = SEARCH + "SearchViewPagerFragment;"
CLOUD = SEARCH + "a;"
EDITOR = SEARCH + "SearchActivityBaseFragment;"
OWNER = "Ltv/applemusic/navigation/search/SearchSuggestionOwner;"
CREATE = "(Landroid/view/View;Landroid/os/Bundle;)V"
QUERY = f"({EDITOR}Lcom/apple/android/music/search/e$a;)LLh/i;"


def hook(pc, registers, method):
    return {pc: (3, (f"invoke-static {{{registers}}}, {OWNER}.{method}",))}


HOOKS = {
    (PAGER, "onViewCreated", CREATE): hook(0x74, "v1", "attachPager:(Ljava/lang/Object;)V"),
    (PAGER, "onDestroyView", "()V"): hook(0, "v4", "detachPager:(Ljava/lang/Object;)V"),
    (CLOUD, "onViewCreated", CREATE): hook(0xef, "v7, v0, v8",
                                          "attachCloudHints:(Ljava/lang/Object;Landroid/view/View;Ljava/lang/Object;)V"),
    (CLOUD, "onDestroyView", "()V"): hook(0, "v3", "detachCloudHints:(Ljava/lang/Object;)V"),
    (EDITOR, "r1", QUERY): hook(0x1d, "v0, v6", "queryChanged:(Ljava/lang/Object;Ljava/lang/String;)V"),
}


def verify_search_suggestions(build_tools, original, patched):
    verify_pair(build_tools, Path(original), Path(patched), HOOKS)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--build-tools", type=Path, required=True)
    parser.add_argument("original", type=Path)
    parser.add_argument("patched", type=Path)
    args = parser.parse_args()
    verify_search_suggestions(args.build_tools, args.original, args.patched)
    print("Search cloud-pager/query hooks and unchanged surrounding DEX verified")
