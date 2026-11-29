"""Check unchanged result pager instructions and the exact native category-owner hooks."""
import argparse
from pathlib import Path

from verify_compose_owner import verify_pair

FRAGMENT = "Lcom/apple/android/music/search/fragments/viewpager/Search2ResultsPagerFragment;"
OWNER = "Ltv/applemusic/navigation/search/SearchResultCategoryOwner;"
CREATE = "(Landroid/view/View;Landroid/os/Bundle;)V"

HOOKS = {
    (FRAGMENT, "onViewCreated", CREATE): {
        0x20: (3, (f"invoke-static {{v8}}, {OWNER}.attach:(Ljava/lang/Object;)V",)),
    },
    (FRAGMENT, "onDestroyView", "()V"): {
        0: (3, (f"invoke-static {{v4}}, {OWNER}.detach:(Ljava/lang/Object;)V",)),
    },
}


def verify_search_result_categories(build_tools, original, patched):
    verify_pair(build_tools, Path(original), Path(patched), HOOKS)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--build-tools", type=Path, required=True)
    parser.add_argument("original", type=Path)
    parser.add_argument("patched", type=Path)
    args = parser.parse_args()
    verify_search_result_categories(args.build_tools, args.original, args.patched)
    print("Native result category hooks and unchanged surrounding DEX verified")
