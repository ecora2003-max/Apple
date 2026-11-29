"""Verify native video owner insertions and preserve the original renderer and secure video path."""

import argparse
from pathlib import Path
import re
import subprocess
import tempfile

from verify_baseline import require
from verify_compose_owner import dump, normalize

PACKAGE = "Lcom/apple/android/music/player2/"
ACTIVITY = PACKAGE + "FullScreenVideoActivity;"
MODEL = PACKAGE + "FullScreenVideoViewModel;"
BRIDGE = "Ltv/applemusic/navigation/compose/PinnedVideoComposeOwner;"
OBJECT = "Ljava/lang/Object;"
INVOKE = f"({OBJECT}{OBJECT}){OBJECT}"
CREATE = (ACTIVITY, "onCreate", "(Landroid/os/Bundle;)V")
CATCH_ADDRESS = re.compile(r"0x([0-9a-f]+)")


def call(registers, method, signature):
    return f"invoke-static {{{registers}}}, {BRIDGE}.{method}:{signature}"


def modifier(method, registers, modifier_register, enabled=False):
    args = OBJECT * 3 + ("Z" if enabled else "")
    return 6, (call(registers, method, f"({args}){OBJECT}"),
               f"move-result-object v{modifier_register}", f"check-cast v{modifier_register}, LO0/i;")


RENDERERS = {
    0x93: modifier("backward", "v1, v3, v6", 1),
    0x102: modifier("playPause", "v1, v4, v6, v5", 1, enabled=True),
    0x15c: modifier("forward", "v1, v3, v6", 1),
    0x1b7: modifier("exit", "v4, v5, v6", 4),
    0x215: modifier("mute", "v3, v4, v5", 3),
}

HOOKS = {
    CREATE: {0x3a: (3, (call("v8, v4", "attach", "(Landroid/app/Activity;Landroid/view/View;)V"),))},
    (ACTIVITY, "onDestroy", "()V"): {
        0: (3, (call("v2", "detach", "(Landroid/app/Activity;)V"),))},
    (MODEL, "setArePlayerControlsVisibleState", "(Z)V"): {
        0: (3, (call("v0", "stateChanged", f"({OBJECT})V"),))},
    (MODEL, "setShowBottomSheet", "(Z)V"): {
        0: (3, (call("v0", "stateChanged", f"({OBJECT})V"),))},
    (PACKAGE + "U;", "invoke", INVOKE): RENDERERS,
    (PACKAGE + "W;", "invoke", INVOKE): {pc + 7: hook for pc, hook in RENDERERS.items()},
}


def activity_exception_table(build_tools, path, shift):
    """Preserve the original SubtitleView fallback and its exact handler range."""
    owner = name = ""
    found = inside = False
    table = []
    with tempfile.TemporaryFile() as stderr:
        with subprocess.Popen([build_tools / "dexdump", "-d", path], stdout=subprocess.PIPE,
                              stderr=stderr, text=True, encoding="utf-8", errors="surrogateescape") as process:
            for raw in process.stdout:
                line = raw.strip()
                if line.startswith("Class descriptor"):
                    owner = line.rsplit("'", 2)[1]
                elif line.startswith("name "):
                    name = line.rsplit("'", 2)[1]
                elif line.startswith("type ") and (owner, name, line.rsplit("'", 2)[1]) == CREATE:
                    found = True
                elif found and line.startswith("catches "):
                    inside = True
                elif inside and line.startswith("positions "):
                    break
                elif inside:
                    table.append(CATCH_ADDRESS.sub(lambda match: f"0x{int(match[1], 16) - shift:04x}", line))
            # Drain the dexdump pipe so any disassembly failure is still observed.
            for _ in process.stdout:
                pass
            require(process.wait() == 0, f"Could not read original video exception table in {path.name}")
        stderr.seek(0)
        require(not stderr.read().strip(), f"Malformed video DEX {path.name}")
    require(len(table) == 2, "Original native subtitle fallback is missing")
    return table


def verify_video_panel_owner(build_tools, original, patched):
    before_other, before = dump(build_tools, original, HOOKS)
    after_other, after = dump(build_tools, patched, HOOKS)
    require(before_other == after_other, "DEX disassembly changed outside the six native Video methods")
    for method, hooks in HOOKS.items():
        original_contract, original_code = before[method]
        patched_contract, patched_code = after[method]
        require(original_contract == patched_contract, f"Native Video register, access or catch contract changed: {method}")
        require(method == CREATE or "catches       : (none)" in original_contract,
                f"Unexpected native Video method unverified exception table: {method}")
        require(original_code and normalize(original_code, {}) == normalize(patched_code, hooks),
                f"Native Video instruction, constant, action or branch target changed: {method}")
    require(activity_exception_table(build_tools, original, 0) == activity_exception_table(build_tools, patched, 3),
            "Original native subtitle fallback catch changed")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("original", type=Path)
    parser.add_argument("patched", type=Path)
    parser.add_argument("--build-tools", type=Path, required=True)
    args = parser.parse_args()
    verify_video_panel_owner(args.build_tools, args.original, args.patched)
    print("Fullscreen video DEX owner checks passed.")
