"""Corrupted Hunllef (Echo) recolour map: writes hunllef_map.json (model 38595, shared by the three
Corrupted Hunllef style forms) and prints the colours as Kotlin (EchoHunllefLook.SOURCES / COLOURS,
same order). Run from a scratch folder: python -I hunllef_map.py

The Raging Echoes picture: the red body turns navy slate, its pink highlights pale lavender, the
dark brown legs and tail dark navy, the lower legs purple and the claws magenta, with a pale disc
under it. The model's base pose is unanimated (its spawn crystals and floor ring show), so colours
were placed by their faces' heights (decode3, y; the claws are the faces at y 0, the ring at y 80)
rather than by a front render. Every colour of the model is mapped.
"""
import json


def hsl(h, s, l):
    return (h << 10) | (s << 7) | max(0, min(127, l))


def parts(c):
    return (c >> 10) & 63, (c >> 7) & 7, c & 127


m = {}
# The reds of the body and crystals: navy slate, a little lighter.
m[65459] = hsl(42, 3, 56)
m[945] = hsl(42, 3, 52)
m[955] = hsl(42, 3, 62)
# The pink highlights: pale lavender.
m[846] = hsl(43, 2, 84)
m[712] = hsl(43, 2, 76)
m[582] = hsl(43, 2, 72)
m[980] = hsl(43, 2, 88)
# The palest pink, mostly the ring under it: pale lilac (the picture's disc).
m[728] = hsl(50, 3, 88)
# Dark brown legs and tail: dark navy, lifted so it does not render black.
m[272] = hsl(43, 2, 24)
m[152] = hsl(43, 2, 30)
m[167] = hsl(43, 2, 44)
# The lowest dark colours (lower legs): purple into magenta.
m[158] = hsl(53, 4, 36)
m[262] = hsl(55, 5, 26)
# The claws, all on the floor: bright magenta.
m[962] = hsl(57, 7, 58)
# The odd small ones: a blue (eyes area), a green pair, black.
m[43968] = hsl(43, 3, 30)
m[20288] = hsl(43, 2, 60)
m[0] = 0

json.dump({str(k): v for k, v in m.items()}, open("hunllef_map.json", "w"), indent=1)
print(f"// {len(m)} colours")
print("SOURCES = listOf(" + ", ".join(str(k) for k in m) + ")")
print("COLOURS = listOf(" + ", ".join(str(v) for v in m.values()) + ")")
for k, v in m.items():
    print(f"//   {k} {parts(k)} -> {v} {parts(v)}")
