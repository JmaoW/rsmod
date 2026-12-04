#!/usr/bin/env python3
"""Builds the patched client script that tells the server about the level-up interface toggle.

    python tools/levelup/gen_toggle_patch.py

The all-settings screen's "Disable level-up interface" toggle flips `option_level_up_message`
(varbit 9452) inside `[proc,settings_clicked_toggle]` (script 3965) with a client-side
`set_varbit`, which the client never sends to the server. That proc is one big switch whose
branches all end by jumping to its final `return`. This patch changes the jump after the 9452
toggle to land on a block appended after the `return`, which sends the new value the way a typed
`::` command is sent and then jumps back to the `return`:

    docheat("levelupmsg " + varbit 9452)

Nothing existing moves, so no other jump or the switch table needs fixing. Writes
`content/areas/misc/isle-of-souls/.../event/cs2/[proc,settings_clicked_toggle]`. Needs
`./gradlew packCache` to reach the cache the client reads.
"""

import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "tools/cs2"))
import cs2lib  # noqa: E402

SCRIPT = 3965
VARBIT = 9452
OUT = (
    ROOT
    / "content/areas/misc/isle-of-souls/src/main/resources/org/rsmod/content/areas/misc/isleofsouls/event/cs2/[proc,settings_clicked_toggle]"
)

JUMP = 6
GET_VARBIT = 25
SET_VARBIT = 27


def main():
    original = cs2lib.raw(SCRIPT)
    s = cs2lib.parse(original)
    assert cs2lib.build(s) == original, "script does not round-trip"
    ins = s["ins"]
    # The toggle: varbit = 1 - varbit, then jump to the end.
    starts = [i for i, x in enumerate(ins) if x == (GET_VARBIT, VARBIT)]
    assert len(starts) == 1, starts
    at = starts[0]
    assert ins[at - 1] == (0, 1) and ins[at + 1] == (4001, 0), ins[at - 1 : at + 3]
    assert ins[at + 2] == (SET_VARBIT, VARBIT), ins[at + 2]
    jump = at + 3
    assert ins[jump][0] == JUMP
    end = jump + 1 + ins[jump][1]
    assert end == len(ins) - 1 and ins[end] == (21, 0), (end, len(ins))
    block = len(ins)
    block_ins = [
        (3, "levelupmsg "),
        (GET_VARBIT, VARBIT),
        (4100, 0),  # append_num
        (5020, 0),  # docheat
    ]
    back = block + len(block_ins)
    block_ins.append((JUMP, end - (back + 1)))
    ins[jump] = (JUMP, block - (jump + 1))
    ins.extend(block_ins)
    out = cs2lib.build(s)
    cs2lib.parse(out)
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_bytes(out)
    print(f"{SCRIPT}: {len(original)} -> {len(out)} bytes, {len(ins)} instructions, jump at {jump}")


if __name__ == "__main__":
    main()
