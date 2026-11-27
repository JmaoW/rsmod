#!/usr/bin/env python3
"""Writes the Isle of Souls crop table: content/skills/farming/.../configs/FarmingCrops.kt.

    python tools/farming/generate.py

Sources (both from tsps, github.com/RSPSApp/tsps, BSD-2, see TSPS_LICENSE):
- source/farming-data.json: crop timings and, for every patch type, which value of the patch's
  transmit varbit draws which state. tsps took both from RuneLite's PatchImplementation.java and
  Produce.java (BSD-2).
- source/Data.Farming.js: levels, XP, produce and protection payments from the Wiki's Seeds tables.

The yield parameters (chance to save a harvest life), disease rates and Tangleroot rates are
copied from tsps Model.Farming.js and Data.Farming.js below; tsps marks the ones the Wiki does
not publish as estimates, and so does this table.

Item names are the Wiki's display names; each is turned into the cache's internal name with
tools/food/objs.json (run tools/food/objdump.py if it is missing).

Run `./gradlew :content:skills:farming:spotlessApply` afterwards: the output is not ktfmt-shaped.
"""
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
HERE = Path(__file__).resolve().parent
OUT = ROOT / "content/skills/farming/src/main/kotlin/org/rsmod/content/skills/farming/configs/FarmingCrops.kt"

# The patch types the isle grows, and the crops of each it keeps.
KINDS = {
    "ALLOTMENT": "Allotment",
    "FLOWER": "Flower",
    "HERB": "Herb",
    "BUSH": "Bush",
    "TREE": "Tree",
    "FRUIT_TREE": "FruitTree",
    "CACTUS": "Cactus",
    "CELASTRUS": "Celastrus",
    "HESPORI": "Hespori",
}
SKIP = {"GOUTWEED", "ANYHERB", "SCARECROW", "WEEDS"}

# tsps Data.Farming.js FORMULAS.disease: chance per growth cycle out of 128.
DISEASE = {"HERB": 27, "FRUIT_TREE": 18, "MAPLE": 13, "MAGIC": 9}
DISEASE_UNPUBLISHED = 16
# tsps Model.Farming.js saveLifeChance: low/high chance-to-save values out of 256.
HERB_LOW = {"GUAM": 25, "MARRENTILL": 28, "TARROMIN": 31, "HARRALANDER": 36, "RANARR": 39,
            "TOADFLAX": 43, "IRIT": 46, "AVANTOE": 50, "KWUARM": 54, "SNAPDRAGON": 57,
            "HUASCA": 59, "CADANTINE": 60, "LANTADYME": 64, "DWARF_WEED": 67, "TORSTOL": 71}
CROP_LOW = {"POTATO": 101, "ONION": 105, "CABBAGE": 107, "TOMATO": 112, "SWEETCORN": 88,
            "STRAWBERRY": 103}
CTS_FIXED = {"CACTUS": (-76, 178), "SNAPE_GRASS": (148, 195), "WATERMELON": (126, 180)}
# tsps Data.Farming.js PET_RATES: Tangleroot base chance (one in), before the level adjustment.
PET = {"HERB": 98364, "FLOWER": 281040, "ALLOTMENT": 281040, "FRUIT_TREE": 9000,
       "SWEETCORN": 224832, "STRAWBERRY": 187360, "WATERMELON": 160594, "SNAPE_GRASS": 173977,
       "REDBERRIES": 44966, "CADAVABERRIES": 37472, "DWELLBERRIES": 32119, "JANGERBERRIES": 28104,
       "WHITEBERRIES": 28104, "POISON_IVY": 28104, "OAK": 22483, "WILLOW": 16059, "MAPLE": 14052,
       "YEW": 11242, "MAGIC": 9368, "CACTUS": 7000, "POTATO_CACTUS": 160594, "CELASTRUS": 9000,
       "HESPORI": 7000}
SAPLING_KINDS = {"TREE", "FRUIT_TREE", "CELASTRUS"}


def objs_by_name():
    path = ROOT / "tools/food/objs.json"
    if not path.exists():
        sys.exit("tools/food/objs.json is missing: run python tools/food/objdump.py first.")
    by = {}
    for o in json.loads(path.read_text(encoding="utf-8")):
        if o["noted"] or o["placeholder"] or not o["name"] or not o["sym"]:
            continue
        by.setdefault(o["name"].lower(), []).append(o)
    return by


def rows():
    text = (HERE / "source/Data.Farming.js").read_text(encoding="utf-8")
    block = text[text.index("const ROWS = ["):text.index("];", text.index("const ROWS = ["))]
    out = {}
    for line in block.splitlines()[1:]:
        line = line.strip().rstrip(",")
        if not line.startswith("["):
            continue
        row = json.loads(line)
        key, seed, produce, level, plant, harvest = row[:6]
        check = row[6] if len(row) > 6 else 0
        payment = row[7] if len(row) > 7 else []
        seeds = row[8] if len(row) > 8 else 1
        out[key] = dict(seed=seed, produce=produce, level=level, plant=plant, harvest=harvest,
                        check=check, payment=payment, seeds=seeds)
    return out


def main():
    data = json.loads((HERE / "source/farming-data.json").read_text(encoding="utf-8"))
    table = rows()
    by = objs_by_name()
    missing = []

    def sym(name):
        if not name:
            return None
        found = by.get(name.lower())
        if not found:
            missing.append(name)
            return None
        return min(found, key=lambda o: o["id"])["sym"]

    def ints(values):
        if values is None:
            return "intArrayOf()"
        return "intArrayOf(" + ", ".join("-1" if v is None else str(v) for v in values) + ")"

    def kstr(s):
        return "null" if s is None else '"' + s + '"'

    entries = []
    for ptype, kind in KINDS.items():
        states = data["states"][ptype]
        for key, visual in states.items():
            if key in SKIP:
                continue
            timing = data["timing"].get(key)
            row = table.get(key)
            if timing is None or row is None:
                sys.exit(f"{key}: no timing or no row")
            name = timing["name"]
            if ptype in SAPLING_KINDS:
                plant_item = sym(f"{name} sapling")
                seedling = sym(f"{name} seedling")
                watered = sym(f"{name} seedling (w)")
            else:
                plant_item = sym(row["seed"])
                seedling = watered = None
            seed = sym(row["seed"])
            produce = sym(row["produce"]) if row["produce"] else None
            payment = [(sym(n), c) for n, c in row["payment"]]
            disease = DISEASE.get(key, DISEASE.get(ptype, DISEASE_UNPUBLISHED))
            if ptype == "HERB":
                low, high = HERB_LOW[key], 80
            elif key in CTS_FIXED:
                low, high = CTS_FIXED[key]
            elif key in CROP_LOW:
                low, high = CROP_LOW[key], 180
            elif ptype == "ALLOTMENT":
                low, high = 100, 180
            elif ptype == "BUSH" or key == "POTATO_CACTUS":
                low, high = 90, 190
            else:
                low, high = 25, 80
            pet = PET.get(key, PET.get(ptype, 0))
            pay = "listOf(" + ", ".join(f'"{n}" to {c}' for n, c in payment if n) + ")"
            entries.append(
                f"""    Crop(
        key = "{key.lower()}",
        name = "{name}",
        kind = PatchKind.{kind},
        seed = {kstr(seed)},
        plantItem = {kstr(plant_item)},
        seedling = {kstr(seedling)},
        wateredSeedling = {kstr(watered)},
        produce = {kstr(produce)},
        level = {row['level']},
        plantXp = {float(row['plant'])},
        harvestXp = {float(row['harvest'])},
        checkXp = {float(row['check'])},
        seedsNeeded = {row['seeds']},
        minutes = {timing['minutes']},
        stages = {timing['stages']},
        regrowMinutes = {timing['regrow']},
        lives = {timing['lives']},
        payment = {pay},
        diseaseChance = {disease},
        saveLow = {low},
        saveHigh = {high},
        petChance = {pet},
        growing = {ints(visual.get('GROWING'))},
        harvestable = {ints(visual.get('HARVESTABLE'))},
        watered = {ints(visual.get('WATERED'))},
        diseased = {ints(visual.get('DISEASED'))},
        dead = {ints(visual.get('DEAD', data['states'][ptype].get('ANYHERB', {}).get('DEAD')))},
        stump = {(visual.get('STUMP') or [-1])[0]},
    ),"""
            )
    if missing:
        sys.exit("Not in the cache: " + ", ".join(sorted(set(missing))))

    weeds = data["states"]["ALLOTMENT"]["WEEDS"]["GROWING"]
    text = f"""package org.rsmod.content.skills.farming.configs

// Generated by tools/farming/generate.py from tsps (github.com/RSPSApp/tsps, BSD-2, see
// tools/farming/TSPS_LICENSE), whose patch states and timings come from RuneLite's
// PatchImplementation.java and Produce.java (BSD-2) and whose levels and XP come from the Wiki's
// Seeds tables. Do not edit: change the generator and run it again.

/** The transmit varbit value of an empty patch with [index] levels of weeds on it (3 = overgrown). */
internal val WEED_VALUES = {ints(weeds)}

internal val FARMING_CROPS: List<Crop> =
    listOf(
{chr(10).join(entries)}
    )
"""
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(text.replace("\n", "\r\n"), encoding="utf-8", newline="")
    print(f"{len(entries)} crops -> {OUT.relative_to(ROOT)}")


if __name__ == "__main__":
    main()
