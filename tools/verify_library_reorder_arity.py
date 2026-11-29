"""Check four-argument reflection lookup and dispatch in the compiled Library reorder owner."""
import re

from verify_baseline import require
from verify_compose_owner import dump

PACKAGE = "Ltv/applemusic/navigation/library/"
OBJECT = "Ljava/lang/Object;"
TAIL = f"{OBJECT * 4}ILjava/util/List;Ljava/util/Map;)V"
MOVE_TAIL = "Ltv/applemusic/navigation/NavigationGraph$Key;"
LOOKUP = "Ljava/lang/Class;.getMethod:(Ljava/lang/String;[Ljava/lang/Class;)Ljava/lang/reflect/Method;"
INVOKE = "Ljava/lang/reflect/Method;.invoke:(Ljava/lang/Object;[Ljava/lang/Object;)Ljava/lang/Object;"


def four_arguments(code, suffix):
    arrays = [op for op in code if op.startswith("filled-new-array ") and op.endswith(suffix)]
    require(len(arrays) == 1 and len(re.search(r"\{([^}]+)\}", arrays[0])[1].split(",")) == 4,
            f"Library reorder reflection does not use four arguments ({suffix})")


def verify_library_reorder_arity(build_tools, helper_dex, shared=False):
    owner = PACKAGE + ("LibraryReorderBinding;" if shared else "LibraryCategoryReorder;")
    kind = PACKAGE + "LibraryReorderBinding$Kind;" if shared else ""
    direction = MOVE_TAIL if shared else "I"
    constructor = (owner, "<init>", f"({PACKAGE}PinnedLibraryApi;{kind}{TAIL}")
    move = (owner, "move", f"({MOVE_TAIL}{direction}Ljava/util/Map;){owner[:-1]}$Result;")
    _, methods = dump(build_tools, helper_dex, {constructor: {}, move: {}})

    initialization = [op for _, op in methods[constructor][1]]
    start = [index for index, op in enumerate(initialization) if re.fullmatch(r'const-string v\d+, "pi\.r"', op)]
    require(len(start) == 1, "Library reorder does not resolve the compiled pi.r contract")
    lookup = initialization[start[0]:start[0] + 16]
    end = next((index for index, op in enumerate(lookup) if op.endswith(LOOKUP)), None)
    require(end is not None and any(re.fullmatch(r'const-string v\d+, "invoke"', op) for op in lookup[:end]),
            "Library reorder does not resolve pi.r.invoke")
    four_arguments(lookup[:end], "[Ljava/lang/Class;")

    body = [op for _, op in methods[move][1]]
    start = [index for index, op in enumerate(body)
             if op.startswith("iget-object ") and op.endswith(f"{owner}.invoke:Ljava/lang/reflect/Method;")]
    require(len(start) == 1, "Library reorder does not dispatch its resolved Method")
    dispatch = body[start[0]:start[0] + 14]
    end = next((index for index, op in enumerate(dispatch) if op.endswith(INVOKE)), None)
    require(end is not None, "Library reorder does not call the resolved original callback")
    four_arguments(dispatch[:end], "[Ljava/lang/Object;")
