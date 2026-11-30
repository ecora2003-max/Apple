"""Verify the native Material measure hook while preserving all original placement instructions."""
from verify_baseline import require
from verify_compose_owner import dump
from verify_library_content_owner import normalize

OWNER = "Ltv/applemusic/navigation/settings/AudioQualityConfirmationOwner;"
HOOKS = {
    ("Lw0/j;", "h", "(Lm1/d0;Ljava/util/List;J)Lm1/b0;"): {
        0xB1: (5, [
            (0, "move-object/from16 v5, v19"),
            (2, f"invoke-static {{v2, v5, v0}}, {OWNER}.measured:"
                "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V"),
        ]),
    },
}


def verify_audio_quality_flow_order(build_tools, original, patched):
    old_digest, old_methods = dump(build_tools, original, HOOKS)
    new_digest, new_methods = dump(build_tools, patched, HOOKS)
    require(old_digest == new_digest, "Changes outside the original FlowRow measure")
    for method, hooks in HOOKS.items():
        old_contract, old_code = old_methods[method]
        new_contract, new_code = new_methods[method]
        require(old_contract == new_contract
                and sum(line.startswith("catches ") and line.endswith(": (none)") for line in old_contract) == 1,
                "Native FlowRow measure access/register/catch contract changed")
        require(old_code and normalize(old_code, {}) == normalize(new_code, hooks),
                "Original FlowRow measurement or placement changed")
