# Echo boss looks

Tools for giving a boss its Raging Echoes echo look (see `docs/isle_of_souls_echo_bosses_guide.md`,
section 3). They read the vanilla cache in `.data/cache/vanilla`.

**First look for the echo's own model.** The cache dropped the echo npc types but kept their models
(55512-55710; the guide lists them per boss). All seven echoes built so far use them (2026-11-28).

- `echo_models.py`: finds models no config uses and checks one fits a boss.

      python -I tools/echo/echo_models.py unused 55300 55900     # models no npc/obj/loc/spotanim/idk uses
      python -I tools/echo/echo_models.py match 55567            # npc models with the same vertex/face counts
      python -I tools/echo/echo_models.py fit 4484=55567         # how much of it the boss's ready seq moves

  `fit` compares the models' vertex labels with the label groups the seq's frame base moves (a
  model built for another skeleton twists when animated). Animaya (skeletal) models, such as Sol's,
  can't be compared this way; `match` still works for them.

- `modelcolours.py <npc> ...`: an npc type's models, its recolour pairs, and every face colour of
  each model with how many faces use it, as 16-bit HSL (`h` hue 0-63, `s` saturation 0-7, `l`
  lightness 0-127) and an RGB guess. The model decoding is ported from the client's
  `ModelData.java` (all four model formats).

      python -I tools/echo/modelcolours.py cerberus_attacking

- `render.py <model> <out.png> [yaw] [map.json]`: draws the model twice with flat shading, as it is
  and with a recolour map (`{"source colour": target colour}`). The two newer model formats (ending
  `FF FD` and `FF FE`) are handled, and textures are drawn as plain colour. It takes several models
  at once (`52580,52582,52578`). Needs Pillow, so run it without `-I`.

      python tools/echo/render.py 29270 out.png 160 cerb_map.json

## Recolouring (only for an echo with no model in the cache)

Before the models were found, every echo was a recolour of its normal boss. These scripts made those
maps; their output is no longer used by the code, but they show the method:
`cerberus_map.py`, `sol_map.py`, `thermy_map.py`, `hespori_map.py`, `hunllef_map.py`,
`kalphite_map.py` (two maps, one a form), `kbd_map.py`. Each writes a JSON map and prints the pairs
as Kotlin.

1. `modelcolours.py` on the boss to list its colours, then find where each colour sits on the model
   (a colour shared by two parts can only get one new colour).
2. Write a map like `cerberus_map.py`: navy body, cyan glows, magenta and purple for the third
   colour, as in the Raging Echoes pictures on the wiki (each echo page's gallery).
3. Render and compare, then put the pairs on the echo's npc type with `NpcPluginBuilder.recolours`,
   or send them to one npc with `Npc.customiseBody(recolours = ...)` after giving its type every
   colour as a recolour source that keeps its colour.
