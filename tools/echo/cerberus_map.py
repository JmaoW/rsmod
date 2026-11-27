"""Cerberus (Echo) recolour map: writes cerb_map.json and prints the pairs as Kotlin
(EchoCerberusLook.RECOLOURS). Run from a scratch folder: python -I cerberus_map.py"""
import json


def hsl(h, s, l):
    return (h << 10) | (s << 7) | l


def parts(c):
    return (c >> 10) & 63, (c >> 7) & 7, c & 127


m = {}
# Black body -> dark navy.
m[0] = hsl(42, 2, 30)
m[4] = hsl(42, 2, 36)
# Dark reds of the body and heads -> navy and indigo, a little lighter where the red was lighter.
for c in (904, 908, 912, 916, 920, 922, 924, 926, 929, 931):
    _, _, l = parts(c)
    m[c] = hsl(43, 2, round(30 + l * 0.4))
# Bright red streaks on the heads, ears and shoulders -> teal and cyan.
m[935] = hsl(33, 7, 40)
m[939] = hsl(33, 7, 46)
m[955] = hsl(32, 7, 60)
m[960] = hsl(32, 7, 64)
# Reds that sit on the legs, top to bottom -> dusky purple down to magenta feet.
m[902] = hsl(50, 3, 30)
m[906] = hsl(50, 3, 34)
m[957] = hsl(53, 5, 40)
m[910] = hsl(55, 6, 44)
m[914] = hsl(57, 7, 52)
m[918] = hsl(58, 7, 58)
# Orange and yellow glows (eyes, mouths, the patches on her body) -> cyan.
glows = {1981: 60, 4029: 62, 5053: 64, 6069: 52, 7101: 68, 8125: 72, 9149: 76, 11200: 88}
for c, lum in glows.items():
    m[c] = hsl(32, 7, lum)

json.dump({str(k): v for k, v in m.items()}, open("cerb_map.json", "w"), indent=1)
print(len(m), "pairs")
for k, v in m.items():
    print(f"        {k} to {v}, // {parts(k)} -> {parts(v)}")
