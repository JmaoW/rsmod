"""
Imports tsps's captured npc combat sounds and writes them, with a guess layer, to
api/cache-enricher/.../npc/npc_sounds.toml, which `DefaultNpcCacheEnricher` turns into the
`attack_sound`, `defend_sound` and `death_sound` npc params.

Source: tsps (github.com/RSPSApp/tsps, BSD-2, licence in tools/food/TSPS_LICENSE),
`server/data/definitions/npc-combat-sounds.json`, explained in `docs/npc-combat-sounds.md`. tsps mined
it from rsprox captures of live worlds: `npcs[id]` has `hit` (the npc took a hit), `attack` (it started
an attack) and `death`, each a list of `[synth id, delay in client cycles]`, one picked at random per
event. Here only the first entry is kept (17 lists have more than one) and the delay is dropped (49
entries have one; the script prints them).

Three layers, in the order they win:
1. `npcs.toml` (hand-kept): an npc/event it sets is not written here at all.
2. Captured (`[attack_sound]`, `[defend_sound]`, `[death_sound]`): tsps's values. A captured sound that
   our content code already plays itself (any synth a content `SynthReferences` object names, or a
   `synths.x` it uses) is left out for that npc, as tsps does, so nothing is sent twice. Npcs in
   `SCRIPTED` are left out for the events listed there.
3. Guessed (`[guessed_attack_sound]`, ...): GUESSES, not captures. An npc with a cache op named
   "Attack" and no sound for an event takes the sound of a captured (or npcs.toml) npc that shares
   both its ready and its walk seq (the same animation family `tools/npc-anims/derive_anims.py`
   works from), when that family agrees on one sound. Delete the three sections to drop every guess.

Run from the repo root (the cache path is only needed where `.data/cache` is missing, e.g. a worktree):
    python -I tools/npc-sounds/import_tsps.py <npc-combat-sounds.json> [--cache <dir of vanilla cache>]
"""
import argparse
import collections
import json
import os
import re
import sys

ROOT = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", ".."))
SYMBOLS = os.path.join(ROOT, ".data", "symbols")
ENRICHER = os.path.join(
    ROOT, "api", "cache-enricher", "src", "main", "resources", "org", "rsmod", "api", "cache", "enricher", "npc"
)
NPCS_TOML = os.path.join(ENRICHER, "npcs.toml")
OUT = os.path.join(ENRICHER, "npc_sounds.toml")
BASE_SYNTHS = os.path.join(
    ROOT, "api", "config", "src", "main", "kotlin", "org", "rsmod", "api", "config", "refs", "BaseSynths.kt"
)
CONTENT = os.path.join(ROOT, "content")

# tsps event -> npc param.
EVENTS = {"attack": "attack_sound", "hit": "defend_sound", "death": "death_sound"}

# Npcs whose own script plays a sound for an event in its own way, keyed by npc name: they get no
# captured or guessed value for those events. (Attack sounds set through `NpcAttack.sound` win over
# the param anyway, so only scripts that bypass it need listing.) The synth-id rule in
# `content_synths` already catches the scripts that play the captured sound itself.
SCRIPTED = {}

# Synths content uses only as a param on a few npcs of its own (so never twice), which the synth-id
# rule must not take away from every other npc that has them. 471: God Wars gives its sergeants this
# `death_sound` (GodWarsAggression); live also plays it for goblins and hobgoblins.
NOT_PLAYED_ELSEWHERE = {471}

# A family (ready seq, walk seq) only gives its sound to the npcs in it that have none when at least
# this share of its captured npcs agree on it. Below that the family mixes sounds (humans: the hit
# sound depends on gender and armour, not on the rig), so a guess would often be wrong.
GUESS_AGREEMENT = 0.75


def sym(name):
    out = {}
    with open(os.path.join(SYMBOLS, name), encoding="utf8") as f:
        for line in f:
            a = line.rstrip("\r\n").split("\t")
            if len(a) == 2:
                out[int(a[0])] = a[1]
    return out


def existing_sounds():
    """Npc name -> {param: synth} that npcs.toml sets (blocks keyed by `id` resolve via npc.sym)."""
    npc_names = sym("npc.sym")
    with open(NPCS_TOML, encoding="utf8") as f:
        blocks = f.read().split("[[config]]")
    out = {}
    for block in blocks:
        name = re.search(r"^npc = '([^']+)'", block, re.M)
        if name:
            name = name.group(1)
        else:
            nid = re.search(r"^id = (\d+)", block, re.M)
            if not nid:
                continue
            name = npc_names.get(int(nid.group(1)))
            if name is None:
                continue
        for param in EVENTS.values():
            m = re.search(rf"^{param} = (\d+)", block, re.M)
            if m:
                out.setdefault(name, {})[param] = int(m.group(1))
    return out


def synth_objects(text):
    """The bodies of every `object X : SynthReferences() { ... }` in [text]."""
    for m in re.finditer(r"object\s+\w+\s*:\s*SynthReferences\(\)\s*\{", text):
        depth, p = 1, m.end()
        while depth and p < len(text):
            depth += {"{": 1, "}": -1}.get(text[p], 0)
            p += 1
        yield text[m.end():p]


def content_synths(synth_ids):
    """
    Synth ids our content code plays: every name a content `SynthReferences` object declares, and
    every `synths.x` / `BaseSynths.x` property content uses. Captured values with one of these ids are
    left out for that npc, as tsps leaves out sounds its own plugins already play.
    """
    base_props = {}
    with open(BASE_SYNTHS, encoding="utf8") as f:
        for prop, name in re.findall(r'val (\w+) = find\("([^"]+)"', f.read()):
            base_props[prop] = name
    names = set()
    for dirpath, _, files in os.walk(CONTENT):
        if os.sep + "integration" in dirpath or os.sep + "test" in dirpath:
            continue
        for file in files:
            if not file.endswith(".kt"):
                continue
            with open(os.path.join(dirpath, file), encoding="utf8") as f:
                text = f.read()
            for body in synth_objects(text):
                names.update(re.findall(r'find\("([^"]+)"', body))
            for prop in re.findall(r"\b(?:synths|BaseSynths)\.(\w+)", text):
                if prop in base_props:
                    names.add(base_props[prop])
    return {synth_ids[n] for n in names if n in synth_ids} - NOT_PLAYED_ELSEWHERE


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("tsps_json", help="tsps server/data/definitions/npc-combat-sounds.json")
    ap.add_argument("--cache", help="the vanilla cache dir (default .data/cache/vanilla)")
    args = ap.parse_args()
    if args.cache:
        os.environ["RSMOD_VANILLA_CACHE"] = os.path.abspath(args.cache)
    sys.path.insert(0, os.path.join(ROOT, "tools", "spawns"))
    sys.path.insert(0, os.path.join(ROOT, "tools", "npc-anims"))
    import js5  # noqa: E402
    import convert  # noqa: E402
    import derive_anims  # noqa: E402

    npc_names = sym("npc.sym")
    npc_ids = {v: k for k, v in npc_names.items()}
    seq_names = sym("seq.sym")
    synth_names = sym("synth.sym")
    synth_ids = {v: k for k, v in synth_names.items()}

    group = js5.split_files(js5.read_group(2, 9), js5.ref_table(2)[9])
    stance = {nid: derive_anims.parse_npc(d) for nid, d in group.items()}
    full = {nid: convert._parse_npc(d) for nid, d in group.items()}

    def attackable(nid):
        return any(op and op.lower() == "attack" for op in full.get(nid, {}).get("ops", []))

    def family(nid):
        s = stance.get(nid)
        if s is None or s["ready"] < 0 or s["walk"] < 0:
            return None
        return s["ready"], s["walk"]

    with open(args.tsps_json, encoding="utf8") as f:
        tsps = json.load(f)["npcs"]

    hand = existing_sounds()
    played = content_synths(synth_ids)

    captured = {param: {} for param in EVENTS.values()}  # param -> name -> (synth, tsps id)
    dropped_played, dropped_hand, dropped_scripted, no_name = [], 0, [], []
    multi, delayed = [], []
    for sid in sorted(tsps, key=int):
        nid = int(sid)
        name = npc_names.get(nid)
        if name is None:
            no_name.append(nid)
            continue
        for event, param in EVENTS.items():
            choices = tsps[sid].get(event)
            if not choices:
                continue
            synth, delay = choices[0]
            if len(choices) > 1:
                multi.append((name, param, choices))
            if delay:
                delayed.append((name, param, synth, delay))
            if param in hand.get(name, {}):
                dropped_hand += 1
                continue
            if param in SCRIPTED.get(name, ()):
                dropped_scripted.append((name, param))
                continue
            if synth in played:
                dropped_played.append((name, param, synth))
                continue
            captured[param][name] = (synth, nid)

    # Guess layer: per (ready, walk) family, the sounds its captured/hand-set npcs have.
    family_sounds = {param: collections.defaultdict(collections.Counter) for param in EVENTS.values()}
    family_donor = {param: {} for param in EVENTS.values()}
    for param in EVENTS.values():
        sources = {name: v[0] for name, v in captured[param].items()}
        for name, sounds in hand.items():
            if param in sounds:
                sources.setdefault(name, sounds[param])
        for name, synth in sorted(sources.items(), key=lambda kv: npc_ids.get(kv[0], 1 << 30)):
            nid = npc_ids.get(name)
            fam = family(nid) if nid is not None else None
            if fam is None:
                continue
            family_sounds[param][fam][synth] += 1
            family_donor[param].setdefault((fam, synth), name)

    guessed = {param: {} for param in EVENTS.values()}
    mixed = collections.Counter()
    for nid in sorted(group):
        name = npc_names.get(nid)
        if name is None or not attackable(nid):
            continue
        fam = family(nid)
        if fam is None:
            continue
        for param in EVENTS.values():
            if name in captured[param] or param in hand.get(name, {}):
                continue
            if param in SCRIPTED.get(name, ()):
                continue
            counts = family_sounds[param].get(fam)
            if not counts:
                continue
            synth, top = counts.most_common(1)[0]
            if top / sum(counts.values()) < GUESS_AGREEMENT:
                mixed[param] += 1
                continue
            if synth in played:
                continue
            guessed[param][name] = (synth, family_donor[param][(fam, synth)])

    def synth_label(synth):
        return synth_names.get(synth, f"synth_{synth}")

    with open(OUT, "w", encoding="utf8", newline="\r\n") as f:
        f.write("# Generated by tools/npc-sounds/import_tsps.py. Do not edit; re-run the script.\n")
        f.write("# `npc_name = synth id`. Values set in npcs.toml win over everything here.\n")
        f.write("# Captured sections: tsps's npc-combat-sounds.json (rsprox captures of live worlds,\n")
        f.write("# github.com/RSPSApp/tsps, BSD-2). attack_sound = the npc starts an attack,\n")
        f.write("# defend_sound = it takes a hit, death_sound = it dies.\n")
        for param in EVENTS.values():
            f.write(f"\n[{param}]\n")
            for name in sorted(captured[param], key=lambda n: npc_ids[n]):
                synth, nid = captured[param][name]
                f.write(f'"{name}" = {synth} # {synth_label(synth)} (tsps npc {nid})\n')
        f.write("\n# GUESSES, not captures: an attackable npc with no sound takes the one of a captured npc with\n")
        f.write("# the same ready and walk seqs (named after the comment). Delete these three sections to drop them.\n")
        for param in EVENTS.values():
            f.write(f"\n[guessed_{param}]\n")
            for name in sorted(guessed[param], key=lambda n: npc_ids[n]):
                synth, donor = guessed[param][name]
                f.write(f'"{name}" = {synth} # {synth_label(synth)} (from {donor})\n')

    for param in EVENTS.values():
        print(f"{param}: {len(captured[param])} captured, {len(guessed[param])} guessed "
              f"({mixed[param]} npcs in families that disagree)")
    print(f"left out: {dropped_hand} set in npcs.toml, {len(dropped_played)} already played by content, "
          f"{len(dropped_scripted)} scripted; {len(no_name)} tsps npc ids have no symbol name")
    for name, param, synth in dropped_played:
        print(f"  played by content: {name} {param} {synth} ({synth_label(synth)})")
    print(f"{len(multi)} event lists with more than one choice (first kept):")
    for name, param, choices in multi:
        print(f"  {name} {param} {choices}")
    print(f"{len(delayed)} first choices with a delay (dropped):")
    for name, param, synth, delay in delayed:
        print(f"  {name} {param} {synth} delay {delay}")
    print(f"wrote {OUT}")


if __name__ == "__main__":
    main()
