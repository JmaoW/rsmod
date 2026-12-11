#!/usr/bin/env python3
"""Builds the Isle of Souls Construction data file from tsps's tables and our rev 233 cache.

    python tools/construction/build_data.py

Writes content/areas/misc/isle-of-souls/src/main/resources/.../construction/construction_data.json.

Sources:
- tools/construction/tsps/*.json: copies of tsps's `server/plugins/skills/construction/data`
  (RSPSApp/tsps, BSD-2, LICENSE beside them; commit 473a88a5). They give what the cache lacks:
  each piece's experience, built loc ids (one per hotspot variant), build animation, the
  hotspot loc ids and which furniture a hotspot offers, and the house styles' wall/window/door locs.
- The cache's DB tables 110 `furniture`, 111 `poh_room` and 112 `poh_hotspot` give names, levels,
  materials, room costs and levels, and each room's template position (`source_offset`, in tiles
  from 1856,5696).

tsps reads a newer cache whose room templates sit 168 chunks further north. Every room's position
is taken from our cache's `source_offset` and checked against tsps's minus 168. Every loc, obj and
seq id is checked against .data/symbols, and every hotspot loc against the template squares.
"""

import gzip
import bz2
import json
import struct
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "tools/spawns"))
sys.path.insert(0, str(ROOT / "tools/slayer"))
import js5  # noqa: E402
import dbdump  # noqa: E402

TOOL = Path(__file__).resolve().parent
TSPS = TOOL / "tsps"
OUT = ROOT / ("content/areas/misc/isle-of-souls/src/main/resources/org/rsmod/content/areas/misc/"
              "isleofsouls/construction/construction_data.json")
SYMBOLS = ROOT / ".data/symbols"

TSPS_CHUNK_Y_SHIFT = 168
TEMPLATE_BASE_X, TEMPLATE_BASE_Z = 1856, 5696
ANY_NAILS = 32923
STAT_CONSTRUCTION = 22

# tsps's FURNITURE_GROUPS (House.Construction.js): hotspots that list a group offer its members.
GROUPS = {
    "PARLOUR_CHAIRS": ["CRUDE_WOODEN_CHAIR", "WOODEN_CHAIR", "ROCKING_CHAIR", "OAK_CHAIR", "OAK_ARMCHAIR",
                       "TEAK_ARMCHAIR", "MAHOGANY_ARMCHAIR"],
    "RUGS": ["BROWN_RUG", "RUG", "OPULENT_RUG"],
    "BOOKCASES": ["WOODEN_BOOKCASE", "OAK_BOOKCASE", "MAHOGANY_BOOKCASE"],
    "FIREPLACES": ["CLAY_FIREPLACE", "STONE_FIREPLACE", "MARBLE_FIREPLACE"],
    "CURTAIN": ["TORN_CURTAINS", "CURTAINS", "OPULENT_CURTAINS"],
    "GUARDS": ["SKELETON_GUARD", "GUARD_DOG", "HOBGOBLIN", "BABY_RED_DRAGON", "HUGE_SPIDER", "TROLL_GUARD",
               "HELLHOUND"],
    "DUNGEON_TRAPS": ["SPIKE_TRAP", "MAN_TRAP", "TANGLE_VINE", "MARBLE_TRAP", "TELEPORT_TRAP"],
    "DUNGEON_DOORS": ["OAK_DOOR", "STEEL_PLATED_DOOR", "MARBLE_DOOR"],
    "DUNGEON_LIGHTINGS": ["CANDLES", "TORCH", "SKULL_TORCH"],
    "DUNGEON_DECORATIONS": ["DECORATIVE_BLOOD", "DECORATIVE_PIPE", "HANGING_SKELETON"],
    "HALL_STAIRS_UP": ["HALL_RUG", "HALL_OPULENT_RUG", "OAK_STAIRCASE_UP", "TEAK_STAIRCASE_UP", "SPIRAL_STAIRCASE",
                       "MARBLE_STAIRCASE_UP", "MARBLE_SPIRAL_STAIRCASE"],
    "HALL_STAIRS_DOWN": ["HALL_RUG", "HALL_OPULENT_RUG", "OAK_STAIRCASE_DOWN", "TEAK_STAIRCASE_DOWN",
                         "SPIRAL_STAIRCASE", "MARBLE_STAIRCASE_DOWN", "MARBLE_SPIRAL_STAIRCASE"],
}

# The League hall: in our cache (poh_room row, template in square 29,90), left out by tsps.
LEAGUE_HALL_KEY = "LEAGUE_HALL"


def load_syms(name):
    out = {}
    for line in (SYMBOLS / f"{name}.sym").read_text(encoding="utf-8").splitlines():
        parts = line.split("\t")
        if len(parts) == 2 and parts[0].isdigit():
            out[int(parts[0])] = parts[1]
    return out


def jhash(s):
    h = 0
    for c in s:
        h = (31 * h + ord(c)) & 0xFFFFFFFF
    return h - (1 << 32) if h >= (1 << 31) else h


def map_names():
    d = js5.read_group(255, 5)
    proto = d[0]
    pos = 1 + (4 if proto >= 6 else 0)
    pos += 1  # flags (names present)

    def big(p):
        if proto >= 7 and d[p] & 0x80:
            return int.from_bytes(d[p:p + 4], "big") & 0x7FFFFFFF, p + 4
        return int.from_bytes(d[p:p + 2], "big"), p + 2

    count, pos = big(pos)
    ids, acc = [], 0
    for _ in range(count):
        v, pos = big(pos)
        acc += v
        ids.append(acc)
    names = {}
    for g in ids:
        names[int.from_bytes(d[pos:pos + 4], "big", signed=True)] = g
        pos += 4
    return names


def xtea_decrypt(data, key):
    out = bytearray(data)
    k = [x & 0xFFFFFFFF for x in key]
    for b in range(len(data) // 8):
        v0, v1 = struct.unpack(">II", data[b * 8:b * 8 + 8])
        delta = 0x9E3779B9
        s = (delta * 32) & 0xFFFFFFFF
        for _ in range(32):
            v1 = (v1 - ((((v0 << 4) ^ (v0 >> 5)) + v0) ^ (s + k[(s >> 11) & 3]))) & 0xFFFFFFFF
            s = (s - delta) & 0xFFFFFFFF
            v0 = (v0 - ((((v1 << 4) ^ (v1 >> 5)) + v1) ^ (s + k[s & 3]))) & 0xFFFFFFFF
        out[b * 8:b * 8 + 8] = struct.pack(">II", v0, v1)
    return bytes(out)


def smart(b, p):
    if b[p] < 128:
        return b[p], p + 1
    return int.from_bytes(b[p:p + 2], "big") - 32768, p + 2


def ext_smart(b, p):
    total = 0
    v, p = smart(b, p)
    while v == 32767:
        total += 32767
        v, p = smart(b, p)
    return total + v, p


def square_locs(sx, sz, names, keys):
    """Every loc of a keyed map square: (id, level, localX, localZ, shape, angle)."""
    group = names.get(jhash(f"l{sx}_{sz}"))
    if group is None:
        return None
    raw = js5.read_raw(5, group)
    comp, length = raw[0], int.from_bytes(raw[1:5], "big")
    body = raw[5:]
    key = keys.get((sx << 8) | sz)
    if key is None:
        return None
    enc = (length + (4 if comp else 0)) // 8 * 8
    body = xtea_decrypt(body[:enc], key) + body[enc:]
    data = gzip.decompress(body[4:4 + length]) if comp == 2 else bz2.decompress(b"BZh1" + body[4:4 + length])
    out, p, lid = [], 0, -1
    while True:
        dl, p = ext_smart(data, p)
        if dl == 0:
            break
        lid += dl
        packed = 0
        while True:
            dp, p = smart(data, p)
            if dp == 0:
                break
            packed += dp - 1
            attr = data[p]
            p += 1
            out.append((lid, packed >> 12, (packed >> 6) & 63, packed & 63, attr >> 2, attr & 3))
    return out


def cache_tables():
    colnames = {}
    import re
    for line in (SYMBOLS / "dbcol.sym").read_text(encoding="utf-8").splitlines():
        m = re.match(r"([a-z_]+):(\d+)\t(.*)", line)
        if m:
            colnames[(m.group(1), int(m.group(2)))] = m.group(3).split(":", 1)[1]
    rownames = load_syms("dbrow")
    tables = {110: "furniture", 111: "poh_room", 112: "poh_hotspot"}
    files = js5.ref_table(2)[38]
    group = js5.split_files(js5.read_group(2, 38), files)
    out = {name: {} for name in tables.values()}
    for row_id, data in group.items():
        table, columns = dbdump.decode_row(data)
        if table not in tables:
            continue
        tname = tables[table]
        out[tname][row_id] = {
            "name": rownames.get(row_id),
            "cols": {colnames.get((tname, c), f"col{c}"): v["values"] for c, v in columns.items()},
        }
    return out


def main():
    problems = []
    locs = load_syms("loc")
    objs = load_syms("obj")
    seqs = load_syms("seq")
    loc_by_name = {v: k for k, v in locs.items()}

    t_rooms = json.loads((TSPS / "rooms.json").read_text())
    t_hotspots = json.loads((TSPS / "hotspots.json").read_text())
    t_furniture = json.loads((TSPS / "furniture.json").read_text())
    t_chunks = json.loads((TSPS / "template-chunks.json").read_text())
    t_styles = json.loads((TSPS / "house-styles.json").read_text())
    db = cache_tables()

    keys = {e["mapsquare"]: e["key"] for e in json.loads((ROOT / ".data/cache/xteas.json").read_text())}
    names = map_names()

    # --- Rooms -----------------------------------------------------------------------------
    room_rows = {}
    for row_id, row in db["poh_room"].items():
        rtype = row["cols"].get("room_type", [[-1]])[0][0]
        if rtype > 0:
            room_rows[rtype] = (row_id, row)

    rooms = []
    for t in t_rooms:
        row_id, row = room_rows[t["id"]]
        off = row["cols"]["source_offset"][0]
        chunk_x = (TEMPLATE_BASE_X + off[0]) // 8
        chunk_z = (TEMPLATE_BASE_Z + off[1]) // 8
        if (chunk_x, chunk_z) != (t["sourceChunkX"], t["sourceChunkY"] - TSPS_CHUNK_Y_SHIFT):
            problems.append(f"room {t['key']}: cache chunk {(chunk_x, chunk_z)} vs tsps "
                            f"{(t['sourceChunkX'], t['sourceChunkY'] - TSPS_CHUNK_Y_SHIFT)}")
        level = row["cols"]["level_requirement"][0][1]
        cost = row["cols"]["cost"][0][0]
        floor = row["cols"].get("floor_restriction", [[0]])[0][0]
        rooms.append({
            "key": t["key"], "id": t["id"], "row": row_id, "name": t["name"],
            "chunkX": chunk_x, "chunkZ": chunk_z, "level": level, "cost": cost,
            "outdoors": t["outdoors"], "basement": t["basement"], "floorRestriction": floor,
            "hotspots": [h for h in t["hotspots"] if h != "EMPTY"],
        })

    # The League hall: the cache's row and template, its hotspots by name.
    league = [(rt, r) for rt, (rid, r) in room_rows.items() if "league" in (r["name"] or "")]
    if league:
        rtype, row = league[0]
        row_id = room_rows[rtype][0]
        off = row["cols"]["source_offset"][0]
        rooms.append({
            "key": LEAGUE_HALL_KEY, "id": rtype, "row": row_id,
            "name": row["cols"]["name"][0][0] or "league hall",
            "chunkX": (TEMPLATE_BASE_X + off[0]) // 8, "chunkZ": (TEMPLATE_BASE_Z + off[1]) // 8,
            "level": row["cols"]["level_requirement"][0][1], "cost": row["cols"]["cost"][0][0],
            "outdoors": False, "basement": False,
            "floorRestriction": row["cols"].get("floor_restriction", [[0]])[0][0],
            "hotspots": [],  # filled below from the cache's hotspot rows
            "hotspotRows": [h[0] for h in row["cols"].get("hotspot", [])],
        })
    else:
        problems.append("no League hall row in poh_room")

    # --- Furniture -------------------------------------------------------------------------
    fdb = db["furniture"]
    furniture = []
    known_keys = {f["key"] for f in t_furniture}
    for t in t_furniture:
        row = fdb.get(t.get("menuRowId"))
        entry = {
            "key": t["key"], "row": t.get("menuRowId", -1), "xp": t["experience"],
            "anim": t["buildAnimationId"], "locs": t["objectIds"],
        }
        for extra in ("secondSkillExperience", "savesAs", "tool", "farmingExperience"):
            if extra in t:
                entry[extra] = t[extra]
        if t.get("buildSound") is False:
            entry["silent"] = True
        materials = []
        upgrade = None
        for m in t["materials"]:
            if m.get("source") in known_keys:
                upgrade = m["source"]
            elif "itemId" in m:
                materials.append({"obj": m["itemId"], "count": m["amount"]})
        if row:
            cols = row["cols"]
            entry["name"] = cols["name"][0][0]
            for obj, count in cols.get("material_cost", []):
                if obj == ANY_NAILS:
                    entry["nails"] = count
                else:
                    materials.append({"obj": obj, "count": count})
            levels = cols.get("level_requirement", [])
            entry["level"] = next((lv for st, lv in levels if st == STAT_CONSTRUCTION), 1)
            others = [{"stat": st, "level": lv} for st, lv in levels if st != STAT_CONSTRUCTION]
            if others:
                entry["otherLevels"] = others
            if cols.get("hidden_in_build_menu", [[0]])[0][0] == 1:
                entry["hidden"] = True
            entry["menuObj"] = cols.get("model_obj", [[-1]])[0][0]
        else:
            entry["name"] = t["key"].replace("_", " ").capitalize()
            entry["level"] = t.get("level", 1)
            entry["menuObj"] = t.get("menuItemId", -1)
        if upgrade:
            entry["upgradeFrom"] = upgrade
        entry["materials"] = materials
        furniture.append(entry)

    # --- Hotspots --------------------------------------------------------------------------
    hotspots = []
    for t in t_hotspots:
        if t["key"] == "EMPTY":
            continue
        offers = []
        for key in t["buildables"]:
            offers.extend(GROUPS.get(key, [key]))
        hotspots.append({"key": t["key"], "locs": t["objectIds"], "offers": offers})

    # League hall: hand data (tsps leaves the room out). Rows and materials are the cache's
    # (furniture rows 6008-6022); built locs by name from loc.sym; experience from the OSRS Wiki
    # "League hall" page (2026-12-06). The Trailblazer rug and globe need league reward items the
    # isle does not have, so they are left out.
    league_pieces = [
        # key, cache row, wiki xp, built locs (per hotspot loc variant)
        ("LEAGUE_PEDESTAL_1", 6008, 86, ["poh_leaguehall_pedestal_1_simple"]),
        ("LEAGUE_PEDESTAL_2", 6008, 86, ["poh_leaguehall_pedestal_2_simple"]),
        ("LEAGUE_PEDESTAL_3", 6008, 86, ["poh_leaguehall_pedestal_3_simple"]),
        ("LEAGUE_ORNATE_PEDESTAL_1", 6009, 2106, ["poh_leaguehall_pedestal_1_decorative"]),
        ("LEAGUE_ORNATE_PEDESTAL_2", 6009, 2106, ["poh_leaguehall_pedestal_2_decorative"]),
        ("LEAGUE_ORNATE_PEDESTAL_3", 6009, 2106, ["poh_leaguehall_pedestal_3_decorative"]),
        ("LEAGUE_RUG", 6010, 60, ["poh_leaguehall_rug_middle_1", "poh_leaguehall_rug_side_1",
                                  "poh_leaguehall_rug_corner_1"]),
        ("LEAGUE_OPULENT_RUG", 6011, 360, ["poh_leaguehall_rug_middle_2", "poh_leaguehall_rug_side_2",
                                           "poh_leaguehall_rug_corner_2"]),
        ("LEAGUE_OAK_TROPHY_CASE", 6013, 360, ["poh_leaguehall_trophycase_oak"]),
        ("LEAGUE_MAHOGANY_TROPHY_CASE", 6014, 1440, ["poh_leaguehall_trophycase_mahogany"]),
        ("LEAGUE_BANNER_STAND", 6015, 40, ["poh_leaguehall_bannerstand_simple"]),
        ("LEAGUE_ORNATE_BANNER_STAND", 6016, 1300, ["poh_leaguehall_bannerstand_decorative"]),
        ("LEAGUE_OAK_OUTFIT_STAND", 6017, 240, ["poh_leaguehall_outfitstand_oak"]),
        ("LEAGUE_MAHOGANY_OUTFIT_STAND", 6018, 860, ["poh_leaguehall_outfitstand_mahogany"]),
        ("LEAGUE_STATUE", 6019, 120, ["poh_leaguehall_statue_simple"]),
        ("LEAGUE_ORNATE_STATUE", 6020, 3600, ["poh_leaguehall_statue_decorative"]),
        ("LEAGUE_ACCOMPLISHMENT_SCROLL", 6022, 310, ["poh_leaguehall_accomplishment_scroll"]),
    ]
    league_hotspots = [
        ("LEAGUE_PEDESTAL_SPACE_1", ["poh_leaguehall_pedestal_hotspot_1"], ["LEAGUE_PEDESTAL_1", "LEAGUE_ORNATE_PEDESTAL_1"]),
        ("LEAGUE_PEDESTAL_SPACE_2", ["poh_leaguehall_pedestal_hotspot_2"], ["LEAGUE_PEDESTAL_2", "LEAGUE_ORNATE_PEDESTAL_2"]),
        ("LEAGUE_PEDESTAL_SPACE_3", ["poh_leaguehall_pedestal_hotspot_3"], ["LEAGUE_PEDESTAL_3", "LEAGUE_ORNATE_PEDESTAL_3"]),
        ("LEAGUE_RUG_SPACE", ["poh_leaguehall_rug_middle_hotspot", "poh_leaguehall_rug_side_hotspot",
                              "poh_leaguehall_rug_corner_hotspot"], ["LEAGUE_RUG", "LEAGUE_OPULENT_RUG"]),
        ("LEAGUE_TROPHY_CASE_SPACE", ["poh_leaguehall_trophycase_hotspot"],
         ["LEAGUE_OAK_TROPHY_CASE", "LEAGUE_MAHOGANY_TROPHY_CASE"]),
        ("LEAGUE_BANNER_STAND_SPACE", ["poh_leaguehall_bannerstand_hotspot"],
         ["LEAGUE_BANNER_STAND", "LEAGUE_ORNATE_BANNER_STAND"]),
        ("LEAGUE_OUTFIT_STAND_SPACE", ["poh_leaguehall_outfitstand_hotspot"],
         ["LEAGUE_OAK_OUTFIT_STAND", "LEAGUE_MAHOGANY_OUTFIT_STAND"]),
        ("LEAGUE_STATUE_SPACE", ["poh_leaguehall_statue_hotspot"], ["LEAGUE_STATUE", "LEAGUE_ORNATE_STATUE"]),
        ("LEAGUE_SCROLL_SPACE", ["poh_leaguehall_accomplishment_scroll_hotspot"], ["LEAGUE_ACCOMPLISHMENT_SCROLL"]),
    ]
    build_anim = next(f["anim"] for f in furniture if f["key"] == "CRUDE_WOODEN_CHAIR")
    for key, row_id, xp, loc_names in league_pieces:
        cols = fdb[row_id]["cols"]
        levels = cols["level_requirement"]
        furniture.append({
            "key": key, "row": row_id, "xp": xp, "anim": build_anim,
            "locs": [loc_by_name[n] for n in loc_names],
            "name": cols["name"][0][0],
            "level": next(lv for st, lv in levels if st == STAT_CONSTRUCTION),
            "menuObj": cols.get("model_obj", [[-1]])[0][0],
            "materials": [{"obj": o, "count": c} for o, c in cols["material_cost"] if o != ANY_NAILS],
        })
    known_keys |= {k for k, *_ in league_pieces}
    for key, loc_names, offers in league_hotspots:
        hotspots.append({"key": key, "locs": [loc_by_name[n] for n in loc_names], "offers": offers})
    lh = next((r for r in rooms if r["key"] == LEAGUE_HALL_KEY), None)
    if lh:
        lh.pop("hotspotRows", None)
        lh["hotspots"] = [k for k, *_ in league_hotspots]

    # --- Styles ----------------------------------------------------------------------------
    styles = []
    for index, s in enumerate(t_styles):
        sx = 29 + index // 4
        squares = [(sx, 89), (sx, 90)]
        ok = all(((x << 8) | z) in keys for x, z in squares)
        doors_present = False
        if ok:
            found = set()
            for x, z in squares:
                for lid, lvl, *_ in square_locs(x, z, names, keys) or []:
                    if lvl == index % 4:
                        found.add(lid)
            doors_present = all(d in found for d in s["doorHotspots"])
        missing = [i for i in [s["wall"], s["window"], *s["doors"], *s["doorHotspots"]] if i not in locs]
        styles.append({
            "index": index, "name": s["name"], "level": s["level"], "cost": s["cost"],
            "wall": s["wall"], "window": s["window"], "doorHotspots": s["doorHotspots"],
            "doors": s["doors"], "jingle": s.get("loadingJingle", 112),
            "available": ok and doors_present and not missing and "blueprint" not in s
                         and "holiday" not in s,
        })
        if missing:
            problems.append(f"style {s['name']}: locs not in loc.sym {missing}")

    # --- Template checks -------------------------------------------------------------------
    template_locs = {}
    for x, z in [(29, 89), (29, 90)]:
        for lid, lvl, lx, lz, shape, angle in square_locs(x, z, names, keys) or []:
            if lvl != 0:
                continue
            chunk = (x * 8 + lx // 8, z * 8 + lz // 8)
            template_locs.setdefault(chunk, set()).add(lid)
    hotspot_by_key = {h["key"]: h for h in hotspots}
    for room in rooms:
        chunk_locs = template_locs.get((room["chunkX"], room["chunkZ"]), set())
        if not chunk_locs:
            problems.append(f"room {room['key']}: no template locs at {room['chunkX']},{room['chunkZ']}")
        for hk in room["hotspots"]:
            h = hotspot_by_key.get(hk)
            if h is None:
                problems.append(f"room {room['key']}: unknown hotspot {hk}")
                continue
            if not any(l in chunk_locs for l in h["locs"]):
                problems.append(f"room {room['key']}: hotspot {hk} has no loc in the template")
    # Pieces newer than our cache (the window styles added after rev 233) are dropped.
    too_new = {f["key"] for f in furniture if any(l >= 0 and l not in locs for l in f["locs"])}
    if too_new:
        print(f"dropped (locs newer than this cache): {sorted(too_new)}")
    furniture[:] = [f for f in furniture if f["key"] not in too_new]
    for h in hotspots:
        h["offers"] = [k for k in h["offers"] if k not in too_new]
        h["locs"] = [l for l in h["locs"] if l < 0 or l in locs]
    known_keys -= too_new
    for f in furniture:
        for l in f["locs"]:
            if l >= 0 and l not in locs:
                problems.append(f"furniture {f['key']}: loc {l} not in loc.sym")
        for m in f["materials"]:
            if m["obj"] not in objs:
                problems.append(f"furniture {f['key']}: obj {m['obj']} not in obj.sym")
        if f["anim"] >= 0 and f["anim"] not in seqs:
            problems.append(f"furniture {f['key']}: seq {f['anim']} not in seq.sym")
    for h in hotspots:
        for l in h["locs"]:
            if l >= 0 and l not in locs:
                problems.append(f"hotspot {h['key']}: loc {l} not in loc.sym")
        for k in h["offers"]:
            if k not in known_keys:
                problems.append(f"hotspot {h['key']}: offers unknown furniture {k}")

    def chunk(name):
        c = t_chunks[name]
        return {"chunkX": c["sourceChunkX"], "chunkZ": c["sourceChunkY"] - TSPS_CHUNK_Y_SHIFT}

    door_hotspot_ids = sorted(k for k, v in locs.items() if v.startswith("poh_hotspot_door"))
    data = {
        "_source": "tools/construction/build_data.py (tsps data, BSD-2, plus the rev 233 cache)",
        "templateChunks": {k: chunk(k) for k in ("groundFloor", "basementFloor", "blank")},
        "dynamicWindow": loc_by_name.get("poh_dynamic_window", -1),
        "previewWall": loc_by_name.get("poh_preview_wall", -1),
        "roomDoorHotspots": door_hotspot_ids,
        "styles": styles,
        "rooms": rooms,
        "hotspots": hotspots,
        "furniture": furniture,
    }
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(json.dumps(data, indent=1), encoding="utf-8")
    print(f"rooms {len(rooms)}, hotspots {len(hotspots)}, furniture {len(furniture)}, "
          f"styles {sum(s['available'] for s in styles)}/{len(styles)} available")
    print(f"{len(problems)} problems")
    for p in problems:
        print("  " + p)


if __name__ == "__main__":
    main()
