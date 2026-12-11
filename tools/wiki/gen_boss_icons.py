"""Writes the boss icons for the wiki's Bosses pages, from the vanilla cache.

    python tools/wiki/gen_boss_icons.py

Each icon is the 25 x 25 sprite the game's hiscores use for that boss (the same sprites the RuneLite
hiscore panel shows; RuneLite names them SpriteID.IconBoss25x25), saved as
wiki/assets/bosses/<key>.png. A key is a boss page id or a fight id from wiki/data/bosses.js. Pages
show [page id] by default, or the list in their `icons: [...]` (Dagannoth Kings shows all three);
a page with several fights also puts each fight's icon by its heading, if there is one.
"""
import importlib.util
import os

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.normpath(os.path.join(HERE, "..", ".."))
# Loaded by path, like gen_skill_icons.py: tools/spawns has a module of the same name as sprites' js5.
_spec = importlib.util.spec_from_file_location("cs2_sprites", os.path.join(ROOT, "tools", "cs2", "sprites.py"))
sprites = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(sprites)

# Hiscore boss sprite group for each key (rev 233; ids from RuneLite's SpriteID.IconBoss25x25).
SPRITES = {
    "zulrah": 4279, "vorkath": 4281, "kalphite_queen": 4270, "king_black_dragon": 4274,
    "scurrius": 5635, "obor": 4261, "bryophyta": 4262,
    "dagannoth_rex": 4293, "dagannoth_prime": 4294, "dagannoth_supreme": 4292,
    # The wilderness pairs share one icon each on the hiscores.
    "callisto": 5622, "artio": 5622, "venenatis": 5624, "spindel": 5624, "vetion": 5623, "calvarion": 5623,
    "kreearra": 4285, "graardor": 4282, "zilyana": 4284, "kril": 4283,
    "fight_caves": 5629, "jad": 5629, "inferno": 5630, "zuk": 5630,
    "toa": 4297, "toa_expert": 4298, "tob": 4290, "cox": 4288, "olm": 4288, "cox_cm": 4296,
    "gauntlet": 4278, "hunllef": 4278, "corrupted_gauntlet": 4295,
    "colosseum": 5636, "sol": 5636,
    "cerberus": 4280, "grotesque_guardians": 4264, "thermonuclear_smoke_devil": 4277, "hespori": 4271,
    "kraken": 4275, "corporeal_beast": 4287, "alchemical_hydra": 4289, "barrows": 4267,
}


def main():
    out = os.path.join(ROOT, "wiki", "assets", "bosses")
    os.makedirs(out, exist_ok=True)
    for name, group in SPRITES.items():
        w, h, rgba = sprites.frames(group)[0]
        sprites.write_png(os.path.join(out, name + ".png"), w, h, rgba)
    print(f"{len(SPRITES)} boss icons written to {os.path.relpath(out, ROOT)}")


if __name__ == "__main__":
    main()
