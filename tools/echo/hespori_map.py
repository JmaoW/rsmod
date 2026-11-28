"""Hespori (Echo) recolour maps: writes hespori_map.json (model 42856, the A Night at the Theatre
Hespori the Echo is made from) and hespori_flower_map.json (model 42859, its flowers), and prints
the pairs as Kotlin (EchoHesporiLook.RECOLOURS / FLOWER_RECOLOURS). Run from a scratch folder:
python -I hespori_map.py

The Raging Echoes picture: the green-grey body turns lavender slate, the bright green leaves and
glows cyan, and the roots fade from purple into magenta, with a pink disc at the base. Every colour
of both models is listed (heights from decode3: the colours with a median below -230 are the body,
the rest the legs and roots). The flowers have no picture: the same scheme is a guess.
"""
import json


def hsl(h, s, l):
    return (h << 10) | (s << 7) | max(0, min(127, l))


def parts(c):
    return (c >> 10) & 63, (c >> 7) & 7, c & 127


body = {}
# The bright greens (leaves, the glow down its arms and face): cyan.
body[28608] = hsl(32, 7, 84)
body[22464] = hsl(32, 7, 84)
body[26547] = hsl(33, 7, 72)
body[28459] = hsl(32, 7, 64)
body[28190] = hsl(33, 6, 52)
# The grey-green body: lavender slate, a little lighter.
for c in (24743, 23733, 14507, 10398, 17571, 16549, 24730, 17566, 21660, 21662, 17575, 21667,
          23723, 21671, 27947, 27943, 25771):
    _, _, l = parts(c)
    body[c] = hsl(43, 2, l + 12)
# The legs and roots, darkening downwards: purple into magenta.
body[26913] = hsl(50, 3, 44)
body[26917] = hsl(52, 3, 48)
body[28946] = hsl(55, 4, 30)
body[26908] = hsl(56, 5, 40)
body[26904] = hsl(58, 6, 38)
body[27028] = hsl(58, 6, 32)
body[798] = hsl(58, 6, 34)
# The disc at its base (and one face under it): pink.
body[25104] = hsl(58, 4, 62)
body[43968] = hsl(58, 4, 62)

flower = {}
flower[28608] = hsl(32, 7, 84)
flower[28451] = hsl(32, 7, 56)
flower[28459] = hsl(32, 7, 64)
flower[16545] = hsl(43, 2, 45)
flower[14490] = hsl(57, 5, 34)

json.dump({str(k): v for k, v in body.items()}, open("hespori_map.json", "w"), indent=1)
json.dump({str(k): v for k, v in flower.items()}, open("hespori_flower_map.json", "w"), indent=1)
for name, m in (("RECOLOURS", body), ("FLOWER_RECOLOURS", flower)):
    print(f"// {name}: {len(m)} pairs")
    for k, v in m.items():
        print(f"            {k} to {v}, // {parts(k)} -> {parts(v)}")
