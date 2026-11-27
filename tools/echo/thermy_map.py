"""Thermonuclear smoke devil (Echo) recolour map: writes thermy_map.json and prints the pairs as
Kotlin (EchoThermyLook.RECOLOURS). Run from a scratch folder: python -I thermy_map.py

The Raging Echoes picture: the grey body turns slate purple, the yellow tips and rings cyan, and the
dark green legs magenta with pink edges. Every colour of model 36012 is listed. The flat disc at
its base shares the tips' yellow, so it turns cyan (the picture shows it pink).
"""
import json


def hsl(h, s, l):
    return (h << 10) | (s << 7) | max(0, min(127, l))


def parts(c):
    return (c >> 10) & 63, (c >> 7) & 7, c & 127


m = {}
# Grey body and the olive-grey bands: slate purple.
for c in (37925, 37929, 37933, 37937, 45, 61, 43051, 7341, 9519, 10541):
    _, _, l = parts(c)
    m[c] = hsl(44, 2, l + 6)
# The eye's blue-grey rim: a lighter slate blue.
for c in (41143, 41149, 41154, 41162):
    _, _, l = parts(c)
    m[c] = hsl(41, 2, l + 6)
# The yellow tips, rings and eye: cyan.
m[11222] = hsl(32, 7, 82)
# The lower body, darkening into the legs: purple to magenta.
m[32798] = hsl(52, 3, 40)
m[21530] = hsl(56, 4, 40)
m[16532] = hsl(58, 6, 44)
m[14734] = hsl(58, 5, 28)  # also the eye: kept dark
# The yellow edges low on the legs: bright pink.
m[11090] = hsl(58, 6, 72)
m[11200] = hsl(58, 6, 64)

json.dump({str(k): v for k, v in m.items()}, open("thermy_map.json", "w"), indent=1)
print(len(m), "pairs")
for k, v in m.items():
    print(f"            {k} to {v}, // {parts(k)} -> {parts(v)}")
