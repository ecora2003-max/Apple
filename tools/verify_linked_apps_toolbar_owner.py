"""Verify the linked-apps toolbar producer hook and unchanged original actions."""
from verify_baseline import require
from verify_compose_owner import dump
from verify_library_content_owner import normalize

FRAGMENT = "Lcom/apple/android/music/settings2/fragment/SDKLinkedAppsSettingsFragment;"
OWNER = "Ltv/applemusic/navigation/settings/SettingsListOwner;"
METHOD = (FRAGMENT, "PageContent", "(Lz0/m;I)V")
HOOKS = {METHOD: {0x1C6: (5, [
    (0, "move-object/from16 v12, v21"),
    (2, f"invoke-static {{v12, v0, v6}}, {OWNER}.linkedAppsToolbar:"
        "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V"),
])}}


def verify_linked_apps_toolbar_owner(build_tools, original, patched):
    old_digest, old_methods = dump(build_tools, original, HOOKS)
    new_digest, new_methods = dump(build_tools, patched, HOOKS)
    require(old_digest == new_digest, "Changed methods outside the linked-apps toolbar producer")
    old_contract, old_code = old_methods[METHOD]
    new_contract, new_code = new_methods[METHOD]
    require(old_contract == new_contract
            and sum(line.startswith("catches ") and line.endswith(": (none)") for line in old_contract) == 1,
            "Native linked-apps toolbar access/register/catch contract changed")
    require(old_code and normalize(old_code, {}) == normalize(new_code, HOOKS[METHOD]),
            "Original toolbar model, conditions, or actions changed")
