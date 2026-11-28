"""Finds models no config uses (such as the Raging Echoes echo bosses') and checks they fit a boss.

    python -I tools/echo/echo_models.py unused <lo> <hi>       models in [lo, hi] no npc/obj/loc/spotanim/idk uses
    python -I tools/echo/echo_models.py match <model,...>      npc models with the same vertex and face counts
    python -I tools/echo/echo_models.py fit <seq>=<model,...>  how much of the models a seq's skeleton moves

Reads the vanilla cache in `.data/cache/vanilla`. `fit` compares the vertex labels of the models with
the label groups the seq's frame base (archive 1) moves: a model built for another skeleton shares
few of them, and its animation twists it. Use the boss's ready seq (`modelcolours.py` decodes npcs).
Models in the two newer formats (ending FF FD and FF FE) are read; older ones are skipped.
"""
import collections
import os
import sys
from pathlib import Path

ROOT = Path(os.environ.get("ROOT", Path(__file__).resolve().parents[2]))
sys.path.insert(0, str(ROOT / "tools/spawns"))
sys.path.insert(0, str(ROOT / "tools/npc-anims"))
sys.path.insert(0, str(ROOT / "tools/echo"))
ARGS = sys.argv[:]
sys.argv = sys.argv[:1]  # modelcolours runs its main on import.
import js5  # noqa: E402
import modelcolours  # noqa: E402
sys.argv = ARGS


class Reader:
    def __init__(self, data):
        self.d, self.p = data, 0

    def u8(self):
        self.p += 1
        return self.d[self.p - 1]

    def u16(self):
        self.p += 2
        return int.from_bytes(self.d[self.p - 2:self.p], "big")

    def i32(self):
        self.p += 4
        return int.from_bytes(self.d[self.p - 4:self.p], "big")

    def skip(self, n):
        # Not `self.p += n` with a read in n: Python loads p before the read moves it.
        self.p += n

    def string(self):
        end = self.d.index(0, self.p)
        self.p = end + 1

    def params(self):
        for _ in range(self.u8()):
            is_string = self.u8()
            self.skip(3)
            self.string() if is_string else self.i32()

    def recolours(self):
        self.skip(4 * self.u8())


def obj_models(data):
    r, out = Reader(data), []
    while True:
        c = r.u8()
        if c == 0:
            return out
        if c in (1, 24, 26, 78, 79, 90, 91, 92, 93):
            out.append(r.u16())
        elif c in (23, 25):
            out.append(r.u16())
            r.u8()
        elif c in (2, 3) or 30 <= c < 40:
            r.string()
        elif c in (4, 5, 6, 7, 8, 75, 94, 95, 97, 98, 110, 111, 112, 139, 140, 148, 149, 204, 205,
                   207, 209, 210, 211):
            r.u16()
        elif c in (11, 16, 65, 206):
            pass
        elif c in (12, 201, 202, 203):
            r.i32()
        elif c in (13, 14, 27, 42, 113, 114, 115, 208, 212):
            r.u8()
        elif c in (40, 41):
            r.recolours()
        elif c == 43:
            r.u8()
            sub = r.u8()
            while sub:
                r.string()
                sub = r.u8()
        elif 100 <= c < 110:
            r.skip(4)
        elif c == 200:
            r.skip(2 * r.u8())
        elif c == 249:
            r.params()
        else:
            raise ValueError(f"obj opcode {c}")


def loc_models(data):
    r, out = Reader(data), []
    while True:
        c = r.u8()
        if c == 0:
            return out
        if c == 1:
            for _ in range(r.u8()):
                out.append(r.u16())
                r.u8()
        elif c == 5:
            out += [r.u16() for _ in range(r.u8())]
        elif c in (2, 3) or 30 <= c < 35:
            r.string()
        elif c in (14, 15, 19, 28, 29, 39, 69, 75, 81):
            r.u8()
        elif c in (17, 18, 21, 22, 23, 27, 62, 64, 73, 74, 89, 90):
            pass
        elif c in (24, 61, 65, 66, 67, 68, 70, 71, 72, 82, 200):
            r.u16()
        elif c in (40, 41):
            r.recolours()
        elif c in (77, 92):
            r.skip(6 if c == 92 else 4)
            r.skip(2 * (r.u8() + 1))
        elif c == 78:
            r.skip(4)
        elif c == 79:
            r.skip(6)
            r.skip(2 * r.u8())
        elif c == 249:
            r.params()
        else:
            raise ValueError(f"loc opcode {c}")


def spotanim_models(data):
    r, out = Reader(data), []
    while True:
        c = r.u8()
        if c == 0:
            return out
        if c == 1:
            out.append(r.u16())
        elif c in (2, 4, 5, 6):
            r.u16()
        elif c in (7, 8):
            r.u8()
        elif c == 9:
            r.string()
        elif c in (40, 41):
            r.recolours()
        else:
            raise ValueError(f"spotanim opcode {c}")


def idk_models(data):
    r, out = Reader(data), []
    while True:
        c = r.u8()
        if c == 0:
            return out
        if c == 1:
            r.u8()
        elif c == 2:
            out += [r.u16() for _ in range(r.u8())]
        elif c == 3:
            pass
        elif c in (40, 41):
            r.recolours()
        elif 60 <= c < 70:
            out.append(r.u16())
        else:
            raise ValueError(f"idk opcode {c}")


def npc_models(data):
    npc = modelcolours.decode_npc(data)
    return npc["models"] + npc.get("heads", [])


def config_files(group):
    return js5.split_files(js5.read_group(2, group), js5.ref_table(2)[group])


def used_models():
    used = set()
    for group, decode in ((9, npc_models), (10, obj_models), (6, loc_models),
                          (13, spotanim_models), (3, idk_models)):
        for fid, data in config_files(group).items():
            try:
                used.update(decode(data))
            except Exception as e:  # noqa: BLE001
                print(f"config {group}:{fid}: {e}", file=sys.stderr)
    return used


def u16(d, p):
    return int.from_bytes(d[p:p + 2], "big")


def counts(model):
    """(vertices, faces) of a model."""
    d = js5.read_group(7, model)
    h = len(d) - (26 if d[-2:] == b"\xff\xfd" else 23 if d[-2:] in (b"\xff\xfe", b"\xff\xff") else 18)
    return u16(d, h), u16(d, h + 2)


def vertex_labels(model):
    """Each vertex's label byte, or None for a model this reader can't label."""
    d = js5.read_group(7, model)
    if d[-2:] == b"\xff\xfd":
        h = len(d) - 26
        vc, fc = u16(d, h), u16(d, h + 2)
        tc, r12, r13, _, r15, _, r17, _ = d[h + 4:h + 12]
        if r17 != 1:
            return None  # Animaya (skeletal) models keep their groups elsewhere.
        p = tc + vc + fc + (fc if r12 == 1 else 0) + (fc if r13 == 255 else 0) + (fc if r15 == 1 else 0)
        return d[p:p + vc]
    if d[-2:] == b"\xff\xfe":
        h = len(d) - 23
        vc, fc = u16(d, h), u16(d, h + 2)
        tc, _, _, r14 = d[h + 4:h + 8]
        x, y, z, faces, labels = (u16(d, h + 11 + 2 * i) for i in range(5))
        if labels != vc:
            return None
        # Counted back from the header: z, y, x, textures, colours, face indices, alphas, labels.
        p = h - z - y - x - tc * 6 - fc * 2 - faces - (fc if r14 == 1 else 0) - labels
        return d[p:p + vc]
    return None


def skeleton_groups(seq):
    """Every label the frame base of [seq] moves."""
    import derive_anims
    kind, base = derive_anims.Skeletons().of(seq)
    if kind != "frame":
        raise SystemExit(f"seq {seq} is a keyframe (skeletal) seq: no label groups to compare")
    d = js5.read_group(1, base)
    n = d[0]
    p = 1 + n
    sizes = d[p:p + n]
    p += n
    moved = set()
    for size in sizes:
        moved.update(d[p:p + size])
        p += size
    return base, moved


def main():
    if len(sys.argv) < 3:
        raise SystemExit(__doc__)
    cmd = sys.argv[1]
    if cmd == "unused":
        lo, hi = int(sys.argv[2]), int(sys.argv[3])
        used = used_models()
        for m in sorted(k for k in js5.ref_table(7) if lo <= k <= hi and k not in used):
            v, f = counts(m)
            print(f"{m}  {v} vertices, {f} faces")
    elif cmd == "match":
        names = {}
        for line in (ROOT / ".data/symbols/npc.sym").read_text(encoding="utf-8").splitlines():
            a = line.split("\t")
            if len(a) == 2 and a[0].isdigit():
                names[int(a[0])] = a[1]
        by_counts = collections.defaultdict(set)
        for i, data in config_files(9).items():
            try:
                for m in modelcolours.decode_npc(data)["models"]:
                    by_counts[counts(m)].add(f"{m}:{names.get(i, i)}")
            except Exception:  # noqa: BLE001
                pass
        for m in map(int, sys.argv[2].split(",")):
            c = counts(m)
            print(m, c, sorted(by_counts.get(c, ()))[:8] or "-")
    elif cmd == "fit":
        for arg in sys.argv[2:]:
            seq, models = arg.split("=")
            base, moved = skeleton_groups(int(seq))
            have = collections.Counter()
            for m in map(int, models.split(",")):
                labels = vertex_labels(m)
                if labels is None:
                    print(f"model {m}: no vertex labels this reader can compare")
                    continue
                have.update(labels)
            covered = sum(v for k, v in have.items() if k in moved)
            print(f"seq {seq} (frame base {base}), models {models}: {len(set(have) & moved)}/{len(have)}"
                  f" label groups moved, {covered}/{sum(have.values())} vertices animated")
    else:
        raise SystemExit(__doc__)


if __name__ == "__main__":
    main()
