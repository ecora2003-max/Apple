"""Verify result body and submitted-query hooks and preserve all other methods."""
import argparse
from pathlib import Path

from verify_baseline import require
from verify_compose_owner import dump, normalize

PAGE = "Lcom/apple/android/music/search/fragments/viewpager/Search2ResultsPageFragment;"
QUERY = "Lcom/apple/android/music/search/SearchViewModel;"
OWNER = "Ltv/applemusic/navigation/search/SearchResultBodyOwner;"
SET_TERM = (QUERY, "setNewSearchTerm", "(Ljava/lang/String;)V")
HOOKS = {
    (PAGE, "onViewCreated", "(Landroid/view/View;Landroid/os/Bundle;)V"): {
        0xbe: (3, (f"invoke-static {{v5, v7}}, {OWNER}.attach:(Ljava/lang/Object;Landroid/view/View;)V",)),
    },
    (PAGE, "onDestroyView", "()V"): {
        0: (3, (f"invoke-static {{v1}}, {OWNER}.detach:(Ljava/lang/Object;)V",)),
    },
    SET_TERM: {
        2: (3, (f"invoke-static {{v0, v1}}, {OWNER}.queryCommitted:(Ljava/lang/Object;Ljava/lang/String;)V",)),
    },
}


def verify_search_result_body(build_tools, prior, patched):
    prior_digest, prior_methods = dump(build_tools, Path(prior), HOOKS)
    patched_digest, patched_methods = dump(build_tools, Path(patched), HOOKS)
    require(prior_digest == patched_digest, "Original DEX outside the result body hooks changed (including Atmos)")
    for target, hooks in HOOKS.items():
        before, old_code = prior_methods[target]
        after, new_code = patched_methods[target]
        require("catches       : (none)" in before, f"Unexpected native handler tries in {target}")
        if target == SET_TERM:
            require("outs          : 0" in before and "outs          : 2" in after,
                    "Native query hook must allocate exactly two outgoing registers")
            after = ["outs          : 0" if line == "outs          : 2" else line for line in after]
        require(before == after, f"Native method contract changed: {target}")
        require(normalize(old_code, {}) == normalize(new_code, hooks),
                f"Original branches or instructions changed: {target}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--build-tools", type=Path, required=True)
    parser.add_argument("original", type=Path)
    parser.add_argument("patched", type=Path)
    args = parser.parse_args()
    verify_search_result_body(args.build_tools, args.original, args.patched)
    print("Native result body/query hooks and unchanged surrounding DEX verified")
