"""Sol Heredit (Echo) recolour map: writes sol_map.json and prints the pairs as Kotlin
(EchoSolLook.RECOLOURS). Run from a scratch folder: python -I sol_map.py

The Raging Echoes picture: the gold armour and skin turn pale lavender, the dark fur and the
shield's star darker purple-grey, the red cloak purple, the blue trims indigo, and his shins fade to
magenta boots. His eyes share the face's dark brown, so they cannot turn cyan as in the picture.
Every colour of models 52580, 52582 and 52578 is listed; the white of model 52585 (12 faces) and
the throne (52583) are left alone.
"""
import json


def hsl(h, s, l):
    return (h << 10) | (s << 7) | max(0, min(127, l))


def parts(c):
    return (c >> 10) & 63, (c >> 7) & 7, c & 127


GOLD = [  # the gold and brown family (hues 3-7), body to fur, by lightness
    3470, 4626, 3350, 3230, 3226, 5524, 5532, 5648, 5652, 3604, 3974, 4634, 4510, 4758, 4762,
    4886, 4888, 4890, 4892, 4894, 4896, 4898, 4900, 4904, 4908, 4916, 4770, 4774, 5662, 5798,
    5802, 5924, 5930, 5932, 5938, 5940, 6824, 6826, 6832, 6840, 6842, 6848, 6968, 7878, 8000,
    7386, 7626, 7638,
]
# The lowest colours (median height on the shins and boots): magenta, strongest at the bottom.
SHINS = {4898: (53, 4, 52), 4634: (52, 3, 46), 4758: (53, 4, 48), 3470: (51, 2, 40)}
BOOTS = {4900: (57, 6, 54), 4908: (58, 7, 58), 4916: (58, 7, 64)}
GREYS = [39998, 40010, 40026, 40158, 41058, 41062, 41150, 41156, 41166, 41176, 41196, 41438]
BLUES = [43302, 43304, 43306, 40354]
CLOAK = [680]

m = {}
for c in GOLD:
    _, s, l = parts(c)
    # Darker browns stay darker purple-grey; the gold goes pale lavender.
    m[c] = hsl(43, 1 if l > 30 else 2, round(34 + l * 1.05))
for c, (h, s, l) in {**SHINS, **BOOTS}.items():
    m[c] = hsl(h, s, l)
for c in GREYS:
    _, _, l = parts(c)
    m[c] = hsl(43, 1, min(120, l + 8))
for c in BLUES:
    m[c] = hsl(44, 3, 40)
for c in CLOAK:
    m[c] = hsl(45, 3, 52)

json.dump({str(k): v for k, v in m.items()}, open("sol_map.json", "w"), indent=1)
print(len(m), "pairs")
for k, v in m.items():
    print(f"            {k} to {v}, // {parts(k)} -> {parts(v)}")
