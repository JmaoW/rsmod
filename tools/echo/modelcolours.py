"""Face colours of npc models and the recolour pairs of npc types, from the vanilla cache.

    python -I tools/echo/modelcolours.py <npc name or id> ...
"""
import colorsys
import os
import sys
from collections import Counter
from pathlib import Path

ROOT = Path(os.environ.get("ROOT", Path(__file__).resolve().parents[2]))
sys.path.insert(0, str(ROOT / "tools/spawns"))
import js5  # noqa: E402


def u16(b, p):
    return (b[p] << 8) | b[p + 1]


def face_colours(b):
    """(face colours, face textures or None) following ModelData's four decoders."""
    n = len(b)
    if b[-1] == 0xFD and b[-2] == 0xFF:  # method3812
        h = n - 26
        vc, fc = u16(b, h), u16(b, h + 2)
        tc, r12, r13, r14, r15, r16, r17, r18 = b[h + 4:h + 12]
        v19, v20, v21, v22, v23, v24 = (u16(b, h + 12 + 2 * i) for i in range(6))
        p = tc + vc
        if r12 == 1: p += fc
        p += fc
        if r13 == 255: p += fc
        if r15 == 1: p += fc
        p += v24
        if r14 == 1: p += fc
        p += v22
        tex_at = p if r16 == 1 else None
        if r16 == 1: p += fc * 2
        p += v23
        col = p
    elif b[-1] == 0xFE and b[-2] == 0xFF:  # method3889
        h = n - 23
        vc, fc = u16(b, h), u16(b, h + 2)
        tc, r12, r13, r14, r15, r16, r17 = b[h + 4:h + 11]
        v18, v19, v20, v21, v22 = (u16(b, h + 11 + 2 * i) for i in range(5))
        p = vc + fc
        if r13 == 255: p += fc
        if r15 == 1: p += fc
        if r12 == 1: p += fc
        p += v22
        if r14 == 1: p += fc
        p += v21
        col, tex_at = p, None
    elif b[-1] == 0xFF and b[-2] == 0xFF:  # method3814
        h = n - 23
        vc, fc = u16(b, h), u16(b, h + 2)
        tc, r12, r13, r14, r15, r16, r17 = b[h + 4:h + 11]
        v18, v19, v20, v21, v22 = (u16(b, h + 11 + 2 * i) for i in range(5))
        p = tc + vc
        if r12 == 1: p += fc
        p += fc
        if r13 == 255: p += fc
        if r15 == 1: p += fc
        if r17 == 1: p += vc
        if r14 == 1: p += fc
        p += v21
        tex_at = p if r16 == 1 else None
        if r16 == 1: p += fc * 2
        p += v22
        col = p
    else:  # method3815
        h = n - 18
        vc, fc = u16(b, h), u16(b, h + 2)
        tc, r12, r13, r14, r15, r16 = b[h + 4:h + 10]
        v17, v18, v19, v20 = (u16(b, h + 10 + 2 * i) for i in range(4))
        p = vc + fc
        if r13 == 255: p += fc
        if r15 == 1: p += fc
        if r12 == 1: p += fc
        if r16 == 1: p += vc
        if r14 == 1: p += fc
        p += v20
        col, tex_at = p, None
    cols = [u16(b, col + 2 * i) for i in range(fc)]
    tex = None
    if tex_at is not None:
        tex = [u16(b, tex_at + 2 * i) - 1 for i in range(fc)]
    return cols, tex


def hsl_rgb(c):
    hue = (c >> 10) & 63
    sat = (c >> 7) & 7
    lum = c & 127
    r, g, bl = colorsys.hls_to_rgb(hue / 64 + 0.0078125, lum / 128, sat / 8 + 0.0625)
    return "#%02x%02x%02x" % (int(r * 255), int(g * 255), int(bl * 255))


def desc(c):
    return f"{c:5d} (h{(c >> 10) & 63:2d} s{(c >> 7) & 7} l{c & 127:3d}) {hsl_rgb(c)}"


def decode_npc(data):
    b, p = data, 0
    out = {"models": [], "recol": [], "retex": [], "name": None}

    def rd(k):
        nonlocal p
        v = int.from_bytes(b[p:p + k], "big")
        p += k
        return v

    def rs():
        nonlocal p
        e = b.index(0, p)
        s = b[p:e].decode("cp1252")
        p = e + 1
        return s

    while p < len(b):
        c = rd(1)
        if c == 0:
            break
        if c == 1:
            out["models"] = [rd(2) for _ in range(rd(1))]
        elif c == 60:
            out["heads"] = [rd(2) for _ in range(rd(1))]
        elif c == 2:
            out["name"] = rs()
        elif c == 3:
            rs()
        elif c == 12:
            out["size"] = rd(1)
        elif c in (100, 101, 200, 201, 202, 205, 206, 207, 208, 209, 212):
            rd(1)
        elif c in (13, 14, 15, 16, 18, 74, 75, 76, 77, 78, 79, 95, 97, 98, 103, 114, 116, 124,
                   204, 211, 213, 214, 215, 216):
            v = rd(2)
            if c == 13: out["ready"] = v
            if c == 14: out["walk"] = v
        elif c == 17:
            rd(8)
        elif 30 <= c < 35:
            rs()
        elif c == 40:
            out["recol"] = [(rd(2), rd(2)) for _ in range(rd(1))]
        elif c == 41:
            out["retex"] = [(rd(2), rd(2)) for _ in range(rd(1))]
        elif c in (93, 99, 107, 109, 111, 122, 123, 210):
            pass
        elif c == 102:
            flags = rd(1)
            for i in range(flags.bit_length()):
                if flags & (1 << i):
                    p += 4 if b[p] & 0x80 else 2
                    p += 1 if b[p] < 128 else 2
        elif c in (106, 118):
            rd(4)
            if c == 118: rd(2)
            cnt = rd(1)
            out["multi"] = [rd(2) for _ in range(cnt + 1)]
        elif c in (115, 117):
            rd(8)
        elif c == 203:
            p += 5 * (rd(1) + 1)
        elif c == 249:
            for _ in range(rd(1)):
                s = rd(1)
                rd(3)
                rs() if s else rd(4)
        else:
            raise ValueError(f"npc opcode {c}")
    return out


def main():
    syms = {}
    for line in (ROOT / ".data/symbols/npc.sym").read_text(encoding="utf-8").splitlines():
        a = line.split("\t")
        if len(a) == 2 and a[0].isdigit():
            syms[a[1]] = int(a[0])
    rt = js5.ref_table(2)
    npcs = js5.split_files(js5.read_group(2, 9), rt[9])
    for arg in sys.argv[1:]:
        nid = int(arg) if arg.isdigit() else syms[arg]
        n = decode_npc(npcs[nid])
        print(f"== npc {nid} {arg} name={n['name']} size={n.get('size')} models={n['models']}")
        for s, d in n["recol"]:
            print(f"   recol {desc(s)}  ->  {desc(d)}")
        for s, d in n["retex"]:
            print(f"   retex {s} -> {d}")
        for m in n["models"]:
            data = js5.read_group(7, m)
            cols, tex = face_colours(data)
            cnt = Counter(c for i, c in enumerate(cols) if not tex or tex[i] < 0)
            texd = Counter(t for t in tex if t >= 0) if tex else {}
            print(f"   model {m}: {len(cols)} faces, {len(cnt)} colours, textures {dict(texd)}")
            for c, k in cnt.most_common():
                print(f"      {k:4d}x {desc(c)}")


main()
