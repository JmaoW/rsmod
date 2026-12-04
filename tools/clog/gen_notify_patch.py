#!/usr/bin/env python3
"""Builds the patched client scripts that tell the server about the collection log notification toggles.

    python tools/clog/gen_notify_patch.py

The all-settings screen has two toggles for `option_collection_new_item` (varbit 11959, bits
16-18 of the shared settings varp 2856): "new addition chat message" flips bit 0 through
`[proc,script5188]` and "new addition popup" flips bit 1 through `[proc,script5189]`. Both flip the
bit with a client-side `set_varbit`, which the client never sends to the server, so the server
never learns the choice. Each patched script keeps its own body and, just before its `return`
(where both of its branches end), adds the same effect as the player typing a `::` command:

    docheat("clognotify " + varbit 11959)

Writes `content/interfaces/collection-log/src/main/resources/.../cs2/[proc,script5188]` and
`[proc,script5189]`. Needs `./gradlew packCache` to reach the cache the client reads.
"""

import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "tools/cs2"))
import cs2lib  # noqa: E402

VARBIT = 11959
OUT_DIR = (
    ROOT
    / "content/interfaces/collection-log/src/main/resources/org/rsmod/content/interfaces/collectionlog/cs2"
)
SCRIPTS = {5188: 0, 5189: 1}  # script id -> the bit it toggles
RETURN_AT = 15


def expected(bit):
    """The cache's script for one toggle: flip `bit` of varbit 11959, then return."""
    return [
        (25, VARBIT), (0, bit), (4010, 0), (0, 0), (8, 1), (6, 5),  # if testbit(v, bit) == 0
        (25, VARBIT), (0, bit), (4008, 0), (27, VARBIT), (6, 4),  # v = setbit(v, bit)
        (25, VARBIT), (0, bit), (4009, 0), (27, VARBIT),  # else v = clearbit(v, bit)
        (21, 0),  # return
    ]


def main():
    for script, bit in SCRIPTS.items():
        original = cs2lib.raw(script)
        s = cs2lib.parse(original)
        assert cs2lib.build(s) == original, "script does not round-trip"
        ins = s["ins"]
        assert ins == expected(bit), (script, ins)
        # Both branches reach the return: the setbit branch by its jump at index 10 (10 + 1 + 4).
        block = [
            (3, "clognotify "),
            (25, VARBIT),
            (4100, 0),  # append_num
            (5020, 0),  # docheat
        ]
        ins[RETURN_AT:RETURN_AT] = block
        out = cs2lib.build(s)
        cs2lib.parse(out)
        path = OUT_DIR / f"[proc,script{script}]"
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(out)
        print(f"{script}: {len(original)} -> {len(out)} bytes, {len(ins)} instructions")


if __name__ == "__main__":
    main()
