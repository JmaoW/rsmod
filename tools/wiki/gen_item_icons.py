"""Downloads the item icons for the wiki's drop tables from the OSRS wiki.

    python tools/wiki/gen_item_icons.py

Reads every item name on the boss pages (wiki/data/bosses-generated.js: drop tables, uniques and the
collection log lists), asks the OSRS wiki API where each icon's file is, and saves the ones it does not
have yet as wiki/assets/items/<slug>.png. Writes wiki/data/item-icons.js, a name -> file list, which
assets/bosses.js reads so a missing icon never turns into a broken image.

Run gen_bosses.py first. Files already downloaded are kept, so a re-run only fetches new items.
Names the wiki files differently go in ALIASES. Names with no icon are printed at the end.
"""
import json
import os
import re
import subprocess
import time
import urllib.parse
import urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.normpath(os.path.join(HERE, "..", ".."))
GEN = os.path.join(ROOT, "wiki", "data", "bosses-generated.js")
OUT = os.path.join(ROOT, "wiki", "assets", "items")
MANIFEST = os.path.join(ROOT, "wiki", "data", "item-icons.js")
API = "https://oldschool.runescape.wiki/api.php"
AGENT = "isle-of-souls-wiki-icons (hobby game wiki; one-off batch)"

# Our item name -> the wiki's file title (without .png), where they differ.
ALIASES = {
    "Ikkle Hydra": "Ikkle Hydra (serpentine)",
    "Jar of dirt": "Jar of Dirt",
    "Mithril sword": "Mithril shortsword",
    "Pet kraken": "Pet Kraken",
    "Rune sword": "Rune shortsword",
    "Trident of the seas (full)": "Trident of the seas (full) v2",
    "Ikkle hydra": "Ikkle Hydra (serpentine)",
    "Pet general graardor": "General Graardor Jr.",
    "Pet k'ril tsutsaroth": "K'ril Tsutsaroth Jr.",
    "Pet kree'arra": "Kree'arra Jr.",
    "Pet zilyana": "Zilyana Jr.",
    "Smol heredit": "Smol Heredit",
    "Lil' zik": "Lil' Zik",
    "Pet dagannoth rex": "Pet Dagannoth Rex",
    "Pet dagannoth prime": "Pet Dagannoth Prime",
    "Pet dagannoth supreme": "Pet Dagannoth Supreme",
    "Pet smoke devil": "Pet Smoke Devil",
    "Pet snakeling": "Pet Snakeling",
    "Tzrek-jad": "TzRek-Jad",
    "Jal-nib-rek": "Jal-Nib-Rek",
}


def slug(name):
    return re.sub(r"[^a-z0-9]+", "_", name.lower()).strip("_")


def file_title(name):
    t = ALIASES.get(name, name).replace(" ", "_")
    return "File:" + t[0].upper() + t[1:] + ".png"


def names():
    text = open(GEN, encoding="utf8").read()
    data = json.loads(text[text.index("{"):text.rindex("}") + 1])
    out = set()

    def walk(o):
        if isinstance(o, dict):
            if isinstance(o.get("item"), str) and not o.get("table"):
                out.add(o["item"])
            if isinstance(o.get("items"), list):
                out.update(n for n in o["items"] if isinstance(n, str))
            for v in o.values():
                walk(v)
        elif isinstance(o, list):
            for v in o:
                walk(v)

    walk(data)
    # The hand-written drop lists (data/bosses.js, `drops: [[name, chance], ...]`); "Tokkul (8,032)" is Tokkul.
    js = ("global.window={};require(process.argv[1]);const n=new Set();"
          "JSON.stringify(window.ISLE_BOSSES,(k,v)=>{if(k==='drops'&&Array.isArray(v))v.forEach(r=>n.add(r[0]));return v});"
          "console.log(JSON.stringify([...n]))")
    hand = subprocess.run(["node", "-e", js, os.path.join(ROOT, "wiki", "data", "bosses.js")],
                          capture_output=True, text=True, check=True).stdout
    out.update(re.sub(r" \([\d,]+\)$", "", n) for n in json.loads(hand))
    return sorted(out)


def get(url):
    return urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": AGENT})).read()


def main():
    os.makedirs(OUT, exist_ok=True)
    wanted = names()
    urls = {}
    for i in range(0, len(wanted), 40):
        chunk = wanted[i:i + 40]
        titles = {}
        for n in chunk:
            titles.setdefault(file_title(n), []).append(n)
        q = urllib.parse.urlencode({"action": "query", "format": "json", "prop": "imageinfo", "iiprop": "url",
                                    "titles": "|".join(titles)})
        d = json.loads(get(API + "?" + q))["query"]
        # The API normalises titles (spaces, capitals); map each answer back to our name.
        back = {x["to"]: x["from"] for x in d.get("normalized", [])}
        for p in d["pages"].values():
            if "imageinfo" in p:
                for n in titles[back.get(p["title"], p["title"])]:
                    urls[n] = p["imageinfo"][0]["url"]
        time.sleep(0.5)
    # Wiki file names are case-sensitive and not always ours ("Jar of Dirt"): look the rest up by prefix, ignoring case.
    for n in [n for n in wanted if n not in urls]:
        want = file_title(n)[5:].lower()
        q = urllib.parse.urlencode({"action": "query", "format": "json", "list": "allimages",
                                    "aiprefix": want[:1].upper() + want[1:6], "ailimit": 500})
        for im in json.loads(get(API + "?" + q))["query"]["allimages"]:
            if im["name"].lower() == want:
                urls[n] = im["url"]
        time.sleep(0.5)
    have, fetched, missing = {}, 0, []
    for n in wanted:
        if n not in urls:
            missing.append(n)
            continue
        path = os.path.join(OUT, slug(n) + ".png")
        if not os.path.exists(path):
            with open(path, "wb") as f:
                f.write(get(urls[n]))
            fetched += 1
            time.sleep(0.3)
        have[n] = slug(n) + ".png"
    with open(MANIFEST, "w", encoding="utf8") as f:
        f.write("// Generated by tools/wiki/gen_item_icons.py. Do not edit.\nwindow.ISLE_ITEM_ICONS = ")
        json.dump(have, f, indent=1, sort_keys=True)
        f.write(";\n")
    print(f"{len(have)} icons ({fetched} downloaded now), {len(missing)} without one")
    for n in missing:
        print("  no icon:", n)


if __name__ == "__main__":
    main()
