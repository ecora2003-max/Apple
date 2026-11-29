"""Check each full-player bridge and every original instruction and catch target."""

import argparse
from pathlib import Path
import re
import subprocess
import tempfile

from verify_baseline import require
from verify_compose_owner import dump, normalize

PLAYER = "Lcom/apple/android/music/player/fragment/"
SONG = PLAYER + "PlayerSongViewFragment;"
SHEET = PLAYER + "PlayerMainFragment$i;"
BRIDGE = "Ltv/applemusic/navigation/player/SongPanelOwner;"


def hook(address, args, method):
    return {address: (3, (f"invoke-static {{{args}}}, {BRIDGE}.{method}",))}


HOOKS = {
    (SONG, "onViewCreated", "(Landroid/view/View;Landroid/os/Bundle;)V"):
        hook(8, "v1, v2", "attach:(Ljava/lang/Object;Landroid/view/View;)V"),
    (SONG, "onDestroyView", "()V"): hook(0, "v2", "detach:(Ljava/lang/Object;)V"),
    (SONG, "onHiddenChanged", "(Z)V"): hook(3, "v4, v5", "hidden:(Ljava/lang/Object;Z)V"),
    (SHEET, "b", "(Landroid/view/View;F)V"): hook(5, "v5", "sheetChanged:(Ljava/lang/Object;)V"),
    ("Lq8/u2;", "l", "()V"): hook(0x52F, "v1", "controlsRendered:(Ljava/lang/Object;)V"),
}
CATCH_ADDRESS = re.compile(r"0x([0-9a-f]+)")


def exception_tables(build_tools, path, patched):
    tables = {target: [] for target in HOOKS}
    owner = name = ""
    current = None
    inside = False
    with tempfile.TemporaryFile() as stderr:
        with subprocess.Popen([build_tools / "dexdump", "-d", path], stdout=subprocess.PIPE,
                              stderr=stderr, text=True, encoding="utf-8", errors="surrogateescape") as process:
            for raw in process.stdout:
                line = raw.strip()
                if line.startswith("Class descriptor"):
                    owner = line.rsplit("'", 2)[1]
                    current = None
                elif line.startswith("name "):
                    name = line.rsplit("'", 2)[1]
                    current = None
                elif line.startswith("type "):
                    current = (owner, name, line.rsplit("'", 2)[1])
                    inside = False
                if current not in HOOKS:
                    continue
                if line.startswith("catches "):
                    inside = True
                elif line.startswith("positions "):
                    inside = False
                elif inside:
                    at = next(iter(HOOKS[current]))

                    def relocate(match):
                        pc = int(match[1], 16)
                        if patched and pc >= at:
                            require(pc >= at + 3, f"Exception region enters song handler: {current}")
                            pc -= 3
                        return f"0x{pc:04x}"

                    tables[current].append(CATCH_ADDRESS.sub(relocate, line))
            require(process.wait() == 0, f"Could not disassemble player exception tables in {path.name}")
        stderr.seek(0)
        require(not stderr.read().strip(), f"Malformed player exception metadata in {path.name}")
    return tables


def verify_player_panel_owner(build_tools, original, patched):
    original_other, first = dump(build_tools, original, HOOKS)
    patched_other, last = dump(build_tools, patched, HOOKS)
    require(original_other == patched_other, "Changed DEX beyond pinned song-pane methods")
    for method, hooks in HOOKS.items():
        original_contract, original_code = first[method]
        patched_contract, patched_code = last[method]
        require(original_contract == patched_contract, f"Song-pane method contract changed: {method}")
        require(original_code and normalize(original_code, {}) == normalize(patched_code, hooks),
                f"Song-pane original instructions or branches changed: {method}")
    require(exception_tables(build_tools, original, False) == exception_tables(build_tools, patched, True),
            "Native song-pane exception tables changed")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("original", type=Path)
    parser.add_argument("patched", type=Path)
    parser.add_argument("--build-tools", type=Path, required=True)
    args = parser.parse_args()
    verify_player_panel_owner(args.build_tools, args.original, args.patched)
    print("Expanded player DEX owner checks passed.")
