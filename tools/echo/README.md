# Echo boss colours

Tools for recolouring a boss into its Raging Echoes echo version (see
`docs/isle_of_souls_echo_cerberus.md`). They read the vanilla cache in `.data/cache/vanilla`.

- `modelcolours.py <npc> ...`: an npc type's models, its recolour pairs, and every face colour of
  each model with how many faces use it, as 16-bit HSL (`h` hue 0-63, `s` saturation 0-7, `l`
  lightness 0-127) and an RGB guess. The model decoding is ported from the client's
  `ModelData.java` (all four model formats).

      python -I tools/echo/modelcolours.py cerberus_attacking

- `render.py <model> <out.png> [yaw] [map.json]`: draws the model twice with flat shading, as it is
  and with a recolour map (`{"source colour": target colour}`), to compare with the wiki's picture.
  Only the newest model format (ending `FF FD`) is handled, and textures are drawn as plain colour.
  Needs Pillow, so run it without `-I`.

      python tools/echo/render.py 29270 out.png 160 cerb_map.json

- `cerberus_map.py`, `sol_map.py`, `thermy_map.py`: how each echo's map was made.
  Each writes a JSON map and prints the pairs in the form `EchoCerberusLook.RECOLOURS` /
  `EchoSolLook.RECOLOURS` use. `render.py` takes several models at once (`52580,52582,52578`).
- A boss with no spare npc type of the same model can be recoloured per npc instead
  (`Npc.recolourBody`, as Sol Heredit (Echo) is): give its type every colour as a recolour source
  that keeps its colour, and send the echo's colours to the one npc.

How to make the next echo's colours:

1. `modelcolours.py` on the boss to list its colours, then find where each colour sits on the model
   (a colour shared by two parts, such as Cerberus' black body and claws, can only get one new
   colour).
2. Write a map like `cerberus_map.py`: navy body, cyan glows, magenta and purple for the third
   colour, as in the Raging Echoes pictures on the wiki (each echo page's gallery).
3. Render and compare, then put the pairs on the echo's npc type with `NpcPluginBuilder.recolours`.
