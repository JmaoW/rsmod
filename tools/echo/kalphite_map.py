"""Kalphite Queen (Echo) recolour maps: writes kq_crawling_map.json and kq_airborne_map.json and
prints the pairs as Kotlin (EchoKalphiteLook.CRAWLING_RECOLOURS / AIRBORNE_RECOLOURS).
Run from a scratch folder: python -I kalphite_map.py

The Raging Echoes pictures (the 2024-12 uploads of "Kalphite Queen (Echo).png" and "Kalphite Queen
(Echo) 2nd form.png"):
- crawling (models 24597 + 24598): the green body navy, the pale belly plate light slate, the
  antennae pale blue, the orange marks on the abdomen cyan, the legs purple with magenta spikes;
- airborne (models 24602 + 24605 + 24606): the orange body slate, the wings cyan-white, the legs
  purple fading to magenta at the feet, the dark back spikes dark slate, the eyes cyan.
Every colour of each model set is mapped. Where a colour sits was read from its faces' heights and
how far out they are (`|x|`): the airborne queen's wings are the colours far out to the sides.
"""
import json


def hsl(h, s, l):
    return (h << 10) | (s << 7) | max(0, min(127, l))


def parts(c):
    return (c >> 10) & 63, (c >> 7) & 7, c & 127


def body(c, h=43, s=2, lift=6):
    _, _, l = parts(c)
    return hsl(h, s, max(l + lift, 24))


crawl = {}
# The green shell: navy.
for c in (14866, 14868, 5400):
    crawl[c] = body(c, lift=16)
# The very dark green joints: dark indigo.
crawl[15242] = hsl(46, 3, 22)
# The leg plates: purple.
crawl[13976] = hsl(50, 3, 30)
# The pale belly plate: light slate.
crawl[13623] = hsl(42, 1, 60)
crawl[12587] = hsl(42, 2, 48)
# The antennae's light tips: pale blue.
crawl[12738] = hsl(38, 2, 76)
# The dark purple patches on the head and the abdomen's underside: indigo.
crawl[61718] = hsl(46, 3, 30)
# The orange marks on the abdomen: cyan.
crawl[3866] = hsl(32, 7, 66)
# The spikes on the legs and the dark claw parts: magenta.
crawl[286] = hsl(58, 6, 42)
crawl[10762] = hsl(57, 6, 26)
crawl[10514] = hsl(57, 5, 32)
# The tip of the abdomen: magenta.
crawl[62744] = hsl(58, 6, 36)

air = {}
# The dark back spikes and plates: dark slate.
for c in (5400, 5524, 5404, 5648, 5409):
    air[c] = body(c, lift=12)
# The wings: cyan-white.
air[5815] = hsl(32, 4, 82)
air[5696] = hsl(32, 4, 86)
air[5832] = hsl(32, 3, 90)
# The grey eyes: cyan.
air[43086] = hsl(32, 7, 74)
air[43094] = hsl(32, 7, 82)
# The legs, low on the model: purple higher up, magenta at the feet.
for c in (4009, 3885, 4779, 3761):
    _, _, l = parts(c)
    air[c] = hsl(51, 4, l - 8)
for c in (4653,):
    air[c] = hsl(55, 5, 40)
for c in (4001, 3765):
    _, _, l = parts(c)
    air[c] = hsl(58, 6, l + 4)
# Everything else is the orange body: slate.
for c in (4005, 3757, 3889, 4665, 3881, 4657, 5002, 4781, 4777, 4669, 4013, 6713, 4649, 4783,
          4903, 4674, 3982, 6717, 5014, 2977, 5840, 4661, 4785, 6709, 6722, 4003):
    _, _, l = parts(c)
    air[c] = hsl(43, 2, max(l, 26))

for name, m in (("kq_crawling_map.json", crawl), ("kq_airborne_map.json", air)):
    json.dump({str(k): v for k, v in m.items()}, open(name, "w"), indent=1)
    print("//", name, len(m), "pairs")
    for k, v in m.items():
        print(f"            {k} to {v},")
