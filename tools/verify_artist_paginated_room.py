"""Check the audited paginated Artist See-All path without modifying either native DEX."""

import hashlib
import json
import sys
from pathlib import Path

from verify_baseline import require
from verify_compose_owner import dump

APP = "Lcom/apple/android/music/"
ROOM = APP + "room/"
BASE, PAGE = ROOM + "BaseMediaApiRoomFragment;", ROOM + "PaginatedPathRoomFragment;"
CONTROLLER = ROOM + "epoxy/PaginatedPathRoomEpoxyController;"
ERROR = APP + "common/fragment/a;"
VIEW, BUNDLE = "Landroid/view/View;", "Landroid/os/Bundle;"
ITEM, MODEL = APP + "mediaapi/models/MediaEntity;", "Lcom/airbnb/epoxy/w;"
STRING = "Ljava/lang/String;"
CLICK = "(" + VIEW + ")V"

# Fingerprint normalized whole methods (including registers, original branches and callbacks).
DEX2 = [
    (APP + "S0;", "a", "(ILjava/lang/Object;)V"),
    (APP + "f1;", "K", "(Landroidx/databinding/ViewDataBinding;)V"),
    (APP + "f1;", "l", "()I"), ("Lq7/i;", "l", "()I"),
    (APP + "commerce/fragments/w;", "onChanged", "(Ljava/lang/Object;)V"),
    (ERROR, "showResponseErrorPage", "(Z)V"), (ERROR[:-1] + "$b;", "onClick", CLICK),
    ("LW7/b;", "a", "(Landroid/content/Context;" + APP + "model/BaseCollectionItemView;Z"
     + STRING + "Landroid/view/View$OnClickListener;)Landroid/view/ViewGroup;"),
    ("Lq8/V3;", "l0", "(ILjava/lang/Object;)Z"), ("Lq8/V3;", "l", "()V"),
    ("LX8/S;", "onClick", CLICK),
]
DEX3 = [
    (BASE, "onCreateView", "(Landroid/view/LayoutInflater;Landroid/view/ViewGroup;" + BUNDLE + ")" + VIEW),
    (PAGE, "r1", "(" + STRING + ")Lcom/airbnb/epoxy/r;"),
    (PAGE, "onViewCreated", "(" + VIEW + BUNDLE + ")V"), (ROOM + "j;", "onChanged", "(Ljava/lang/Object;)V"),
    (CONTROLLER, "addModels", "(Ljava/util/List;)V"), (CONTROLLER, "buildItemModel", "(I" + ITEM + ")" + MODEL),
    ("Lxa/p;", "invoke", "(Ljava/lang/Object;)Ljava/lang/Object;"), ("Lxa/n;", "a", "(" + ITEM + ")" + STRING),
    ("Lxa/n;", "b", "(I)I"), ("Lxa/r;", "onModelBound", "(" + MODEL + "Ljava/lang/Object;I)V"),
    ("Lxa/q;", "onLongClick", "(" + VIEW + ")Z"), (PAGE, "reload", "()V"),
    (BASE, "onPause", "()V"), (BASE, "onActivityCreated", "(" + BUNDLE + ")V"), (BASE, "onDestroyView", "()V"),
    (PAGE, "onOptionsItemSelected", "(Landroid/view/MenuItem;)Z"),
]


def fingerprint(methods, targets):
    ordered = [(key, methods[key]) for key in sorted(targets)]
    return hashlib.sha256(json.dumps(ordered, separators=(",", ":")).encode("ascii")).hexdigest()


if __name__ == "__main__":
    if len(sys.argv) != 4:
        sys.exit("Usage: verify_artist_paginated_room.py BUILD_TOOLS CLASSES2_DEX CLASSES3_DEX")
    build_tools, classes2, classes3 = map(Path, sys.argv[1:])
    for path, targets, expected in (
        (classes2, DEX2, "a95c3598559060ec359985fbd5ffc99d89e7c129382f989a08de2af4062649bf"),
        (classes3, DEX3, "ed804763d3f95079e5505bebd25ed5a4b25c61cb6580ba629c92fa40912921ed"),
    ):
        _, methods = dump(build_tools, path, dict.fromkeys(targets))
        require(fingerprint(methods, targets) == expected, f"Audited paginated room methods changed in {path.name}")
    print("Paginated room station, placeholder, header, response-error and lifecycle methods verified.")
