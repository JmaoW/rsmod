# Isle of Souls wiki

The player wiki for the Isle of Souls league. Plain HTML, no build step.

- `index.html`: home page
- `play.html`: the Play page (client download, first-start steps, troubleshooting)
- `data/play.js`: the Play page's settings. Paste the zip's share link into `downloadUrl` after
  uploading `tools/client/build/IsleOfSouls-Windows.zip`. Until then the page says the download is
  coming soon. `helpUrl` adds a "Still stuck? Ask in …" line
- `tracker.html`: content tracker (every planned item, % built, tested state)
- `skills.html`, `skill.html?s=<id>`: the Skills section, one template for every skill page
- `data/content.js`: the tracker's data, the file to edit
- `data/skills.js`: the hand-written half of the skill pages (overview, gear, relics, place names)
- `data/skills-generated.js`: the generated half (level tables, where things are, league tasks).
  Do not edit; re-run `python tools/wiki/gen_skills.py` after changing a skill
- `relics.html`: the Relics page (every tier, its passive and its relics)
- `data/relics.js`: the hand-written half of the Relics page (what each relic does)
- `data/relics-generated.js` and `assets/relics/*.png`: the generated half (point thresholds, XP and
  drop rates from the event settings, relic icons from the cache). Do not edit; re-run
  `python tools/wiki/gen_relics.py` after changing a threshold or multiplier
- `bosses.html`, `boss.html?b=<id>`: the Bosses section, one template for every boss, raid and
  minigame page
- `data/bosses.js`: the hand-written half of the boss pages (getting there, team rules, fights, loot)
- `data/bosses-generated.js`: the generated half (stats, drops at league rates, collection log,
  entrances, tasks). Do not edit; re-run `python tools/wiki/gen_bosses.py` after changing a boss
- `pets.html`: every pet, its source on the isle, its looks, and Probita
- `data/pets-generated.js`: the pets page's data. Do not edit; re-run
  `python -I tools/wiki/gen_pets.py`
- `assets/`: shared styles and scripts

## Updating the tracker

Edit `data/content.js`. To mark something tested, set its `tested` to `"passed"`, or to `"issues"`
and add an `issue: "what went wrong"` line. Change `updated` at the top when you edit.

## Viewing it

Double-click `index.html`, or serve the folder:

```bash
python -m http.server 8765 --directory wiki
```

then open http://localhost:8765. It can also be hosted as-is on GitHub Pages or any static host.
