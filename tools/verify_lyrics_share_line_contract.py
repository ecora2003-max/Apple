#!/usr/bin/env python3
"""Read-only checks for the reviewed 7.0.0/1614 Lyrics Share row binding contract."""
import argparse
import hashlib
from pathlib import Path

from verify_baseline import require
from verify_compose_owner import dump, normalize

EPOXY = "Lcom/airbnb/epoxy/"
MUSIC = "Lcom/apple/android/music/"
LYRICS = MUSIC + "common/actionsheet/lyrics/"
CONTROLLER = LYRICS + "ShareLyricsEpoxyController"
LINE = MUSIC + "ttml/javanative/model/LyricsLine$LyricsLineNative;"
SONG = MUSIC + "ttml/javanative/model/SongInfo$SongInfoNative;"
MODEL = EPOXY + "w;"
HOLDER = EPOXY + "K;"
VIEW = "Landroid/view/View;"
LIST = "Ljava/util/List;"
OBJECT = "Ljava/lang/Object;"
BIND = "(" + HOLDER + MODEL + "I" + MODEL + ")V"
CREATE_VIEW = (LYRICS + "ShareLyricsActionSheetFragment;", "onCreateView",
               "(Landroid/view/LayoutInflater;Landroid/view/ViewGroup;Landroid/os/Bundle;)" + VIEW)
ORIGINAL_OBSERVER = "invoke-virtual {v1}, Landroid/view/View;.getViewTreeObserver:()Landroid/view/ViewTreeObserver;"
WINDOW_HOOK = "invoke-static {v0, v1}, Ltv/applemusic/navigation/player/LyricsShareDialogBoundary;.attach:(Ljava/lang/Object;Landroid/view/View;)V"


# Hash normalized instruction text only, excluding DEX-pool indices and absolute file addresses.
# For the picker factory, account for the exact W18 hook and its relocated branch targets.
FRAMEWORK = {
    (EPOXY + "e;", "b", "(ILjava/util/ArrayList;)Z"): (0, None, "af08924466ddbc4932a20b559408fdaa6c395dbd572f5a82ede5158d91e3398e"),
    (EPOXY + "s;", "x", "()" + LIST): (0, None, "57580dbd9a886da52c357a96a4609edb0b875c381f73c52c752dbea0b99f7d6b"),
    (EPOXY + "f;", "y", "(I)" + MODEL): (0, None, "d8f1052454953dda5ba919b710da74356eef02edeaef218dc4b39190c0c3e08f"),
    (EPOXY + "f;", "A", "(" + HOLDER + "I" + LIST + ")V"): (0, None, "b2eeb0f2a7865fe8d4163874475a7313f448afed9abdc68f0e1baabea47e8057"),
    (HOLDER, "t", "(" + MODEL + MODEL + LIST + "I)V"): (0, None, "c99772a748c28477973082e90ceb743a90337944b838a9b3ad2a622150e545bc"),
    (EPOXY + "r;", "onModelBound", BIND): (0, None, "a5249c9ccf9b5200c784b7bb5d4b087aa35be747c911ef259b5cd4eb17b554c6"),
}
ROWS = {
    CREATE_VIEW: (0, None, "427c83a7747f6dc28b52286bcc76e939ff8e7281c815e5fc79868104de81c853"),
    (CONTROLLER + ";", "buildModels", "(" + SONG + "Ljava/util/SortedSet;)V"): (0, None, "dca1916f44cc17529d4097bc5d54e31be7c476078d50ea561542ac1d6e3e9373"),
    (MUSIC + "b1;", "N", "(JLjava/lang/String;)" + MUSIC + "b1;"): (0, None, "eeef84f7f281eb9280ca5268d81a223a1f64399b77630bd224d8e6bc8ca03df9"),
    (MUSIC + "b1;", "a", "(I" + OBJECT + ")V"): (0, None, "93d6b2f22f1270df9718e5ea14aebab32d4025753b2b45dc8c38ba3aa8675b11"),
    (MUSIC + "b1;", "equals", "(" + OBJECT + ")Z"): (0, None, "818f8472f69aa83a9119f7bce5964860fbdb82bf5d0b410a1ebb758f08f8c562"),
    (CONTROLLER + "$a;", "onModelBound", "(" + MODEL + OBJECT + "I)V"): (0, None, "a91c0f2088aeeb198bec4675645e4513bb9fdb313e4bc1a90a9b943f5cccc660"),
    (LYRICS + "m;", "onClick", "(" + VIEW + ")V"): (0, None, "b3c87376cf1c94e52c92a9df546872374d73c837e23ad3a499ee07436ae66cef"),
}


def fingerprint(code, first, stop):
    instructions = [f"{pc:x} {op}\n" for pc, op in code if pc >= first and (stop is None or pc < stop)]
    require(bool(instructions), "Missing Lyrics Share contract instruction range")
    return hashlib.sha256("".join(instructions).encode("utf-8", "surrogateescape")).hexdigest()


def original_picker(code):
    by_pc = dict(code)
    if by_pc.get(0x244) == ORIGINAL_OBSERVER:
        return normalize(code, {})
    require(by_pc.get(0x244) == WINDOW_HOOK and by_pc.get(0x247) == ORIGINAL_OBSERVER,
            "Unexpected Lyrics Share dialog-window hook")
    return normalize(code, {0x244: (3, (WINDOW_HOOK,))})


def verify_methods(methods, contracts):
    for method, (first, stop, expected) in contracts.items():
        code = methods[method][1]
        actual = fingerprint(original_picker(code) if method == CREATE_VIEW else code, first, stop)
        require(actual == expected, f"Lyrics Share contract changed in {method[0]} {method[1]} {method[2]}")


def verify_lyrics_share_line_contract(build_tools, framework, rows):
    for path, contracts in ((framework, FRAMEWORK), (rows, ROWS)):
        _, methods = dump(build_tools, path, contracts)
        verify_methods(methods, contracts)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--build-tools", required=True, type=Path)
    parser.add_argument("framework", type=Path, help="private classes.dex")
    parser.add_argument("rows", type=Path, help="private classes2.dex")
    args = parser.parse_args()
    verify_lyrics_share_line_contract(args.build_tools, args.framework, args.rows)
    print("Verified 13 original Lyrics Share and Epoxy method contracts (static only).")
