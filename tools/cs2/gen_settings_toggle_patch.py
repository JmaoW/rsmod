#!/usr/bin/env python3
"""Builds the patched all-settings toggle script that tells the server about some of its toggles.

    python tools/cs2/gen_settings_toggle_patch.py

The all-settings screen flips its on/off toggles inside `[proc,settings_clicked_toggle]` (script
3965) with a client-side `set_varbit`, which the client never sends to the server. That proc is one
big switch whose branches all end by jumping to its final `return`. For each toggle in TOGGLES this
patch changes the jump after the toggle to land on a block appended after the `return`, which sends
the new value the way a typed `::` command is sent and then jumps back to the `return`:

    docheat("<command> " + varbit)

Nothing existing moves, so no other jump or the switch table needs fixing.

| Varbit | Setting                          | Command      | Server side                        |
|--------|----------------------------------|--------------|------------------------------------|
| 9452   | Disable level-up interface       | levelupmsg   | isle-of-souls `LevelUpScript`      |
| 5697   | Ammo-picking behaviour           | pickammo     | login `PickingSettings`            |
| 5698   | Rune-picking behaviour           | pickrunes    | login `PickingSettings`            |

Writes `content/areas/misc/isle-of-souls/.../event/cs2/[proc,settings_clicked_toggle]` (packed by
`LevelUpScripts`). Needs `./gradlew packCache` to reach the cache the client reads.
"""

import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "tools/cs2"))
import cs2lib  # noqa: E402

SCRIPT = 3965
TOGGLES = {
    9452: "levelupmsg",  # option_level_up_message
    5697: "pickammo",  # take_ammo_toggle
    5698: "pickrunes",  # take_runes_toggle
}
OUT = (
    ROOT
    / "content/areas/misc/isle-of-souls/src/main/resources/org/rsmod/content/areas/misc/isleofsouls/event/cs2/[proc,settings_clicked_toggle]"
)

JUMP = 6
GET_VARBIT = 25
SET_VARBIT = 27


def patch(ins, varbit, command):
    """Points the jump after `varbit`'s toggle at a new block that reports it, then returns."""
    # The toggle: varbit = 1 - varbit, then jump to the end.
    starts = [i for i, x in enumerate(ins) if x == (GET_VARBIT, varbit)]
    assert len(starts) == 1, (varbit, starts)
    at = starts[0]
    assert ins[at - 1] == (0, 1) and ins[at + 1] == (4001, 0), ins[at - 1 : at + 3]
    assert ins[at + 2] == (SET_VARBIT, varbit), ins[at + 2]
    jump = at + 3
    assert ins[jump][0] == JUMP
    end = jump + 1 + ins[jump][1]
    assert ins[end] == (21, 0), (varbit, end)
    block = len(ins)
    block_ins = [
        (3, command + " "),
        (GET_VARBIT, varbit),
        (4100, 0),  # append_num
        (5020, 0),  # docheat
    ]
    back = block + len(block_ins)
    block_ins.append((JUMP, end - (back + 1)))
    ins[jump] = (JUMP, block - (jump + 1))
    ins.extend(block_ins)
    return jump, end


def main():
    original = cs2lib.raw(SCRIPT)
    s = cs2lib.parse(original)
    assert cs2lib.build(s) == original, "script does not round-trip"
    ins = s["ins"]
    final_return = len(ins) - 1
    assert ins[final_return] == (21, 0)
    for varbit, command in TOGGLES.items():
        jump, end = patch(ins, varbit, command)
        assert end == final_return, (varbit, end)
        print(f"{command}: varbit {varbit}, jump at {jump}")
    out = cs2lib.build(s)
    cs2lib.parse(out)
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_bytes(out)
    print(f"{SCRIPT}: {len(original)} -> {len(out)} bytes, {len(ins)} instructions")


if __name__ == "__main__":
    main()
