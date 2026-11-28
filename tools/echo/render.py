"""Renders a type-3 (0xFFFD) or type-2 (0xFFFE) model with flat shading, before and after a recolour map.

    python tools/echo/render.py <model[,model...]> <out.png> [yaw degrees] [map.json]   (needs Pillow, so no -I)
"""
import colorsys
import json
import math
import os
import sys
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(os.environ.get("ROOT", Path(__file__).resolve().parents[2]))
sys.path.insert(0, str(ROOT / "tools/spawns"))
import js5  # noqa: E402


class B:
    def __init__(self, d, p=0):
        self.d, self.p = d, p

    def u8(self):
        self.p += 1
        return self.d[self.p - 1]

    def u16(self):
        self.p += 2
        return (self.d[self.p - 2] << 8) | self.d[self.p - 1]

    def smart(self):
        if self.d[self.p] < 128:
            return self.u8() - 64
        return self.u16() - 49152


def decode3(d):
    h = B(d, len(d) - 26)
    vc, fc = h.u16(), h.u16()
    tc, r12, r13, r14, r15, r16, r17, r18 = (h.u8() for _ in range(8))
    v19, v20, v21, v22, v23, v24 = (h.u16() for _ in range(6))
    # Texture triangles: their render types are the first tc bytes and their data comes after the
    # vertices, so the offsets below hold; the textures themselves are drawn as plain colour.
    p = tc + vc
    o30 = p
    if r12 == 1: p += fc
    o31 = p; p += fc
    o32 = p
    if r13 == 255: p += fc
    o33 = p
    if r15 == 1: p += fc
    o34 = p; p += v24
    o35 = p
    if r14 == 1: p += fc
    o36 = p; p += v22
    o37 = p
    if r16 == 1: p += fc * 2
    o38 = p; p += v23
    o39 = p; p += fc * 2
    o40 = p; p += v19
    o41 = p; p += v20
    o42 = p; p += v21
    flags, bx, by, bz = B(d, tc), B(d, o40), B(d, o41), B(d, o42)
    xs, ys, zs = [], [], []
    x = y = z = 0
    for _ in range(vc):
        f = flags.u8()
        x += bx.smart() if f & 1 else 0
        y += by.smart() if f & 2 else 0
        z += bz.smart() if f & 4 else 0
        xs.append(x); ys.append(y); zs.append(z)
    cb = B(d, o39)
    cols = [cb.u16() for _ in range(fc)]
    alphas = None
    if r14 == 1:
        ab = B(d, o35)
        alphas = [ab.u8() for _ in range(fc)]
    ib, tb = B(d, o36), B(d, o31)
    a = b = c = last = 0
    faces = []
    for _ in range(fc):
        t = tb.u8()
        if t == 1:
            a = ib.smart() + last; b = ib.smart() + a; c = ib.smart() + b; last = c
        elif t == 2:
            b = c; c = ib.smart() + last; last = c
        elif t == 3:
            a = c; c = ib.smart() + last; last = c
        elif t == 4:
            a, b = b, a; c = ib.smart() + last; last = c
        faces.append((a, b, c))
    return xs, ys, zs, faces, cols, alphas


def decode2(d):
    """The older 0xFFFE format (ModelData.decodeType2): only the vertices, faces and colours."""
    h = B(d, len(d) - 23)
    vc, fc = h.u16(), h.u16()
    tc, r12, r13, r14, r15, r16, r17 = (h.u8() for _ in range(7))
    v18, v19, v20, v21, v22 = (h.u16() for _ in range(5))
    p = vc
    o_types = p; p += fc
    if r13 == 255: p += fc
    if r15 == 1: p += fc
    if r12 == 1: p += fc
    p += v22
    o_alpha = p
    if r14 == 1: p += fc
    o_index = p; p += v21
    o_col = p; p += fc * 2
    p += tc * 6
    o_x = p; p += v18
    o_y = p; p += v19
    o_z = p
    flags, bx, by, bz = B(d, 0), B(d, o_x), B(d, o_y), B(d, o_z)
    xs, ys, zs = [], [], []
    x = y = z = 0
    for _ in range(vc):
        f = flags.u8()
        x += bx.smart() if f & 1 else 0
        y += by.smart() if f & 2 else 0
        z += bz.smart() if f & 4 else 0
        xs.append(x); ys.append(y); zs.append(z)
    cb = B(d, o_col)
    cols = [cb.u16() for _ in range(fc)]
    alphas = None
    if r14 == 1:
        ab = B(d, o_alpha)
        alphas = [ab.u8() for _ in range(fc)]
    ib, tb = B(d, o_index), B(d, o_types)
    a = b = c = last = 0
    faces = []
    for _ in range(fc):
        t = tb.u8()
        if t == 1:
            a = ib.smart() + last; b = ib.smart() + a; c = ib.smart() + b; last = c
        elif t == 2:
            b = c; c = ib.smart() + last; last = c
        elif t == 3:
            a = c; c = ib.smart() + last; last = c
        elif t == 4:
            a, b = b, a; c = ib.smart() + last; last = c
        faces.append((a, b, c))
    return xs, ys, zs, faces, cols, alphas


def decode(d):
    """A model in either format the tool reads (ending FF FD or FF FE)."""
    if d[-2] == 0xFF and d[-1] == 0xFE:
        return decode2(d)
    return decode3(d)


def merge(models):
    """Several models of one npc drawn as one."""
    xs, ys, zs, faces, cols, alphas = [], [], [], [], [], []
    for mx, my, mz, mf, mc, ma in models:
        base = len(xs)
        xs += mx; ys += my; zs += mz
        faces += [(a + base, b + base, c + base) for a, b, c in mf]
        cols += mc
        alphas += ma if ma else [0] * len(mf)
    return xs, ys, zs, faces, cols, alphas


def rgb(c, shade):
    hue, sat, lum = (c >> 10) & 63, (c >> 7) & 7, c & 127
    l = max(0.0, min(1.0, lum / 128 * shade))
    r, g, b = colorsys.hls_to_rgb(hue / 64 + 0.0078125, l, sat / 8 + 0.0625)
    return int(r * 255), int(g * 255), int(b * 255)


def render(model, yaw, recol, size=520, pitch=-12):
    xs, ys, zs, faces, cols, alphas = model
    cy, sy = math.cos(math.radians(yaw)), math.sin(math.radians(yaw))
    cp, sp = math.cos(math.radians(pitch)), math.sin(math.radians(pitch))
    pts = []
    for x, y, z in zip(xs, ys, zs):
        x1 = x * cy + z * sy
        z1 = -x * sy + z * cy
        y1 = y * cp - z1 * sp
        z2 = y * sp + z1 * cp
        pts.append((x1, y1, z2))
    minx = min(p[0] for p in pts); maxx = max(p[0] for p in pts)
    miny = min(p[1] for p in pts); maxy = max(p[1] for p in pts)
    scale = (size - 40) / max(maxx - minx, maxy - miny)
    img = Image.new("RGB", (size, size), (255, 255, 255))
    dr = ImageDraw.Draw(img)
    light = (-0.4, -0.7, -0.6)
    ln = math.sqrt(sum(v * v for v in light)); light = tuple(v / ln for v in light)
    order = []
    for i, (a, b, c) in enumerate(faces):
        if alphas and alphas[i] >= 254:
            continue
        pa, pb, pc = pts[a], pts[b], pts[c]
        ux, uy, uz = pb[0] - pa[0], pb[1] - pa[1], pb[2] - pa[2]
        vx, vy, vz = pc[0] - pa[0], pc[1] - pa[1], pc[2] - pa[2]
        nx, ny, nz = uy * vz - uz * vy, uz * vx - ux * vz, ux * vy - uy * vx
        nl = math.sqrt(nx * nx + ny * ny + nz * nz) or 1
        nx, ny, nz = nx / nl, ny / nl, nz / nl
        depth = (pa[2] + pb[2] + pc[2]) / 3
        shade = 0.55 + 0.75 * abs(nx * light[0] + ny * light[1] + nz * light[2])
        order.append((depth, i, shade))
    order.sort(reverse=True)
    for depth, i, shade in order:
        a, b, c = faces[i]
        col = recol.get(cols[i], cols[i])
        poly = [((pts[k][0] - minx) * scale + 20, (pts[k][1] - miny) * scale + 20) for k in (a, b, c)]
        dr.polygon(poly, fill=rgb(col, shade))
    return img


def main():
    mids, out = [int(m) for m in sys.argv[1].split(",")], sys.argv[2]
    yaw = float(sys.argv[3]) if len(sys.argv) > 3 else 0
    recol = {}
    if len(sys.argv) > 4:
        recol = {int(k): v for k, v in json.load(open(sys.argv[4])).items()}
    model = merge([decode(js5.read_group(7, mid)) for mid in mids])
    a = render(model, yaw, {})
    b = render(model, yaw, recol)
    both = Image.new("RGB", (a.width * 2, a.height), (255, 255, 255))
    both.paste(a, (0, 0)); both.paste(b, (a.width, 0))
    both.save(out)


main()
