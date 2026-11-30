"""Verify the Library-owned focus-gain exception and all original primary DEX instructions."""
from pathlib import Path
import sys

from verify_baseline import require
from verify_compose_owner import dump, normalize

GAIN = ("LK/i0$d;", "invoke", "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;")
HOOK = {0x28: (6, (
    "invoke-static {v3}, Ltv/applemusic/navigation/library/LibraryFocusScroll;.owns:(Ljava/lang/Object;)Z",
    "move-result v0",
    "if-nez v0, 003b // +000f",
))}
NATIVE = {
    0x22: "invoke-interface {v4, v0}, Lpi/l;.invoke:(Ljava/lang/Object;)Ljava/lang/Object;",
    0x26: "if-eqz v5, 0065 // +003f",
    0x28: "invoke-virtual {v3}, LO0/i$c;.f2:()LOj/F;",
    0x2B: "move-result-object v0",
    0x2C: "new-instance v1, LK/j0;",
    0x2E: "invoke-direct {v1, v3, v4}, LK/j0;.<init>:(LK/i0;Lkotlin/coroutines/Continuation;)V",
    0x32: "invoke-static {v0, v4, v4, v1, v2}, LOj/g;.c:(LOj/F;Lfi/f;LOj/H;Lpi/p;I)LOj/J0;",
    0x35: "new-instance v0, Lkotlin/jvm/internal/F;",
}


def verify(build_tools, before, after):
    outside, old = dump(build_tools, before, {GAIN: HOOK})
    other, new = dump(build_tools, after, {GAIN: HOOK})
    require(outside == other and old[GAIN][0] == new[GAIN][0], "Unrelated primary DEX instructions or metadata changed")
    original = dict(old[GAIN][1])
    require(all(original.get(pc) == instruction for pc, instruction in NATIVE.items()), "Unknown native focus-gain coroutine")
    require(normalize(old[GAIN][1], {}) == normalize(new[GAIN][1], HOOK), "Original focus callbacks or branch targets changed")


if __name__ == "__main__":
    verify(*(Path(arg) for arg in sys.argv[1:]))
    print("Exact Library focus-scroll guard and original primary DEX instructions verified.")
