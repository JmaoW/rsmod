#!/usr/bin/env python3
"""Prints loc configs (name, size, ops, multiloc) from the vanilla cache.

    python tools/construction/locdump.py 15361 13566 ...
"""

import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "tools/spawns"))
import js5  # noqa: E402

_GROUP = None


def loc_files():
    global _GROUP
    if _GROUP is None:
        files = js5.ref_table(2)[6]
        _GROUP = js5.split_files(js5.read_group(2, 6), files)
    return _GROUP


def decode(data):
    p = 0
    out = {"name": None, "w": 1, "l": 1, "ops": [None] * 5, "multi": None, "blockWalk": 2}

    def u8():
        nonlocal p
        v = data[p]
        p += 1
        return v

    def u16():
        nonlocal p
        v = int.from_bytes(data[p:p + 2], "big")
        p += 2
        return v

    def string():
        nonlocal p
        end = data.index(0, p)
        s = data[p:end].decode("cp1252")
        p = end + 1
        return s

    while p < len(data):
        code = u8()
        if code == 0:
            break
        if code == 1:
            for _ in range(u8()):
                u16(); u8()
        elif code == 2:
            out["name"] = string()
        elif code == 3:
            string()
        elif code == 5:
            for _ in range(u8()):
                u16()
        elif code == 14:
            out["w"] = u8()
        elif code == 15:
            out["l"] = u8()
        elif code == 17:
            out["blockWalk"] = 0
        elif code in (18, 21, 22, 23, 27, 62, 64, 73, 74, 89, 90):
            if code == 27:
                out["blockWalk"] = 1
        elif code in (19, 28, 29, 39, 69, 75, 81):
            u8()
        elif code == 24:
            u16()
        elif 30 <= code < 35:
            s = string()
            out["ops"][code - 30] = None if s.lower() == "hidden" else s
        elif code in (40, 41):
            for _ in range(u8()):
                u16(); u16()
        elif code in (61, 65, 66, 67, 68, 82):
            u16()
        elif code in (70, 71, 72):
            u16()
        elif code in (77, 92):
            vb = u16()
            vp = u16()
            default = u16() if code == 92 else None
            count = u8()
            locs = [u16() for _ in range(count + 1)]
            out["multi"] = {"varbit": None if vb == 0xFFFF else vb, "varp": None if vp == 0xFFFF else vp,
                            "default": default, "locs": [None if v == 0xFFFF else v for v in locs]}
        elif code == 78:
            u16(); u8(); u8()
        elif code == 79:
            u16(); u16(); u8(); u8()
            for _ in range(u8()):
                u16()
        elif code == 200:
            u16()
        elif code == 249:
            for _ in range(u8()):
                is_str = u8()
                p += 3
                if is_str:
                    string()
                else:
                    p += 4
        else:
            out["error"] = f"unknown code {code}"
            break
    return out


def loc(loc_id):
    data = loc_files().get(loc_id)
    return None if data is None else decode(data)


if __name__ == "__main__":
    for arg in sys.argv[1:]:
        print(arg, loc(int(arg)))
