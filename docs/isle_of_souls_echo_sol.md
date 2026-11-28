# Sol Heredit (Echo)

Built 2026-11-26, the second echo boss, after Cerberus (Echo). The Raging Echoes version: the
wiki's "Sol Heredit (Echo)" page as the league ended (revision of 22 January 2025; the boss was not
in the later league, so today's page says the same), and the Raging Echoes picture for his colours.

Code: `content/areas/misc/isle-of-souls/.../colosseum/` (`EchoSolConfigs.kt`, and hooks in
`Colosseum.kt`, `SolHeredit.kt`, `ColosseumScript.kt`, `ColosseumConfigs.kt`, `ColosseumRun.kt`),
`tasks/LeagueEchoTasks.kt`, and new engine support for per-npc looks (`Npc.customiseBody`,
`overrideName`, `overrideCombatLevel`). Tests: `EchoSolTest` (10). Models: found with
`tools/echo/echo_models.py`.

## The way in

- Beating the normal Sol Heredit puts a **Varlamore echo orb** in the rewards chest (the wiki:
  "guaranteed"). Not if one is already in the player's pack, so they do not pile up.
- A player carrying the orb who goes through the tunnel when their team has no run going is asked
  "What will you face?": the Fortis Colosseum, or Sol Heredit (Echo). The orb is not used up.
- An echo run is **wave 12 only**. Minimus's Start-wave starts it at once: no modifier screen (the
  wiki: the same fight "barring the handicaps"). Sol greets the team with one line, jumps down (the
  same cutscene) and lands.
- No Glory, no Colosseum wave or Glory tasks, and it is not a Sol Heredit kill (his kill count and
  kill tasks do not move).

## His looks

- He is the normal Sol npc, given the Echo's own models **per npc**: the client takes a list of
  models for one npc ("body customisation"; the wiki gives his id as "override12821", which is this).
  The models are Raging Echoes' own, still in the cache though no npc uses them (2026-11-28; they
  replaced a per-npc recolour): 55551 is his body, spear and shield as one model in lavender, purple
  and magenta, sent with his small fourth part (52585) as `EchoSolLook.MODELS`; the seated Sol gets
  55550 (his body) on his own throne (52583), `EchoSolLook.SEATED_MODELS`. With them go the name
  "Sol Heredit (Echo)" and combat level 1,953. The client keeps all three for players who see him later.
- Sol's types are not edited for this, so the normal Sol is unchanged.

## The fight

All of the normal Sol fight, with:

- **1,725 hitpoints and 220 Defence** (wiki; the other stats are the normal Sol's), set on the npc.
  His phases come at the same share of his hitpoints (90%, 75%, 50%, 25%, 10%: 1,552, 1,293, 862,
  431, 172).
- **Molten sand from the start**: a beam of light round each player every 3 ticks, as when the
  normal Sol is enraged (once enraged, just that).
- **Healing totems** after each phase change: four totems (1 hitpoint each, so one hit; the
  Sunlight spear's 7x7 special breaks any it reaches). After 8 ticks each heals him 17 every 5 ticks
  until it is killed. They stand on the middle of each side of the floor, and in its four corners
  for the last phase (the wiki: the corners).
- **The light crystals line up with the players**: the first walks along its edge to the tile in
  line with his target every step, the others every other step (the normal crystals patrol their
  edge end to end).

## Rewards

- His chest has wave 12's loot (rolled as for the normal run) plus his uniques: the **Sunlight
  spear** 1 in 5 and the **Sunlit bracers** 1 in 7. The 10th kill always gives the spear and the 14th
  the bracers to a player who has not had them from him (`isle_echo_sol_kills`,
  `isle_echo_sol_uniques`). Each kill says the player's kill count.
- The pet can come from him, as from the normal Sol.
- The spear's special (7x7 slam) was already built. **The bracers' passive (doubling all healing)
  is not built yet.**
- Tasks: an echo boss for `LeagueEchoTasks` ("Kill 1 / 2 / 3 unique Echo Bosses", "Kill 25 / 75
  Echo Bosses", mastery tasks 7-9). With Cerberus (Echo) that makes two unique echo bosses, so "Kill 2
  unique Echo Bosses" and mastery task 8 can now be done. Sol shares his npc type with the normal
  Sol, so the Colosseum publishes `EchoBossKilled` for him (`EchoBoss.npc` is `null`).

## Guesses (the wiki is silent)

- Totems: how many (4), where, the 8-tick wait and the 5-tick heal rate.
- Crystals: what "more aggressively" means (the first follows every step, the others every other).
- That the orb is not given again to a player carrying one, and that the echo run has no Glory.
- His opening line, and the "What will you face?" question.

## Needs `packCache`

- Varps 65127-65128.

## Client checklist

- [ ] The normal Sol (seated and fighting) still looks gold, unchanged.
- [ ] Beating him puts a Varlamore echo orb in the chest.
- [ ] With the orb, the tunnel asks; the echo run's Sol sits in the Echo's model, named "Sol Heredit (Echo)",
      level 1,953. Compare him with the wiki picture once he lands.
- [ ] Start-wave starts him at once, no modifier screen.
- [ ] Sand from the start; four totems at each phase change heal him; killing one stops it.
- [ ] A crystal follows you along its edge.
- [ ] The chest has wave 12's loot and, on kill 10 and 14, the spear and the bracers.
