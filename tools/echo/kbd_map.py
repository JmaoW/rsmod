"""King Black Dragon (Echo) recolour map: writes kbd_map.json and prints the pairs as Kotlin
(EchoKbdLook.RECOLOURS). Run from a scratch folder: python -I kbd_map.py

The Raging Echoes picture ("King Black Dragon (Echo, Raging Echoes League).png", the same as the
2024-12 upload of "King Black Dragon (Echo).png"): a slate-navy body and wings, lavender-white
horns and teeth, cyan eyes, magenta lower legs and feet with pale claws, and a pale pink glow on
the ground under it.

Every colour of models 17414 + 17415 (the heads), 17429 (body and front legs), 17422 (hind legs and
tail) and 17423 (the ground shadow) is mapped. Where a colour sits was read from its faces' heights
(y; 0 is the floor) and how far out they are (|x|):
- 11138 is only low on the body and hind models (y -84..0): the lower legs and feet -> magenta.
- 5206 is the claws at the floor and a ring of a horn: it can only be one colour, pale lavender
  (the claws are near white in the picture, the horns lavender).
- 809 (red) is the eyes -> cyan.
- 0 is the ground shadow (all 28 faces of 17423) and 12 tiny faces by the eyes: the shadow is the
  pink glow, so those specks turn pale pink too.
- 11140 is the wing membrane on the body and a darker shade on the heads and hind legs.
"""
import json


def hsl(h, s, l):
    return (h << 10) | (s << 7) | max(0, min(127, l))


def parts(c):
    return (c >> 10) & 63, (c >> 7) & 7, c & 127


m = {}
# The black scales: slate navy, lifted well out of black so the shading reads.
m[10378] = hsl(43, 2, 40)
m[10502] = hsl(43, 3, 34)
# The wing membrane and the shadowed scales: a lighter, greyer slate (the picture's wings).
m[11140] = hsl(42, 1, 46)
# The lower legs and feet: magenta.
m[11138] = hsl(57, 6, 42)
# The horns and teeth: lavender-white, keeping each shade's lightness.
for c in (5219, 5198, 5214):
    _, _, l = parts(c)
    m[c] = hsl(46, 2, l - 6)
# Claws (and a ring of the horns): pale lavender.
m[5206] = hsl(46, 1, 84)
# Inside the mouth and nostrils: dark indigo.
m[43906] = hsl(45, 3, 16)
# The belly and the underside of the necks: a darker slate.
m[33] = hsl(43, 2, 30)
m[24] = hsl(43, 2, 24)
# The red eyes: cyan.
m[809] = hsl(32, 7, 70)
# The ground shadow: the pale pink glow.
m[0] = hsl(58, 4, 92)

json.dump({str(k): v for k, v in m.items()}, open("kbd_map.json", "w"))
print("    val RECOLOURS: List<Pair<Int, Int>> =")
print("        listOf(")
for k, v in m.items():
    print(f"            {k} to {v},")
print("        )")
