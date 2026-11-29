# King Black Dragon (Echo)

Built 2026-11-27, the seventh echo boss (after Cerberus, Sol Heredit, the Thermonuclear smoke devil,
Hespori, the Corrupted Hunllef and the Kalphite Queen). The Raging Echoes version: the wiki's "King
Black Dragon (Echo)" page as it stood at the league's end (revision 14841220, 22 January 2025, its
"Mechanics"), "King Black Dragon (Echo, Raging Echoes League).png" (the same as the 2024-12 upload
of "King Black Dragon (Echo).png") for its colours, and "Thunder khopesh" (14841234) and
"Thousand-dragon ward" (14841235) for the uniques.

Scoped with the user: **both uniques work** (the khopesh's lightning passive, and the ward's
immunities to everything on its wiki list that the isle has), and the **black dragons it summons
have a normal black dragon's stats** (the wiki gives none).

Code: `content/areas/misc/isle-of-souls/.../kingblackdragon/` (`EchoKingBlackDragon.kt`,
`EchoKbdConfigs.kt`, `ThunderKhopesh.kt`, hooks in `KingBlackDragon.kt` (now `open`) and
`KbdScript.kt`), `tasks/EchoPromises.kt` (a promise can now cover two uniques),
`tasks/LeagueEchoTasks.kt`; the dragonfire module (`DragonWard`, `DragonfireProtection.ward`,
`Dragonfire.strike`, the `EchoBlack` dragon kind); `special-attacks`' `KhopeshLightning` (shared by
the passive and the special) and its Lingering Lightning; `WeaponAttackManager.queueMeleeEchoes`
(new, so the khopesh keeps the combat mastery's echoes). Ward immunity in `PlayerPoison`,
`PlayerVenom`, `KbdScript` (the normal dragon's freeze) and `Vorkath` (its icy breath). Tests:
`EchoKingBlackDragonTest`. Model: found with `tools/echo/echo_models.py`.

## The way in

- The King Black Dragon drops the **Wilderness echo orb** (`draconic_echoing_orb`, 1 in 10 and always by the 10th kill to a player who has none (the event's rate, 2026-11-29; the cache's is 1 in 30); not boosted. Only its type has it, so the Echo (which inherits its table) does not.
- A player carrying it who pulls the lever in the Revenant Caves is asked "What will you face?": the
  King Black Dragon, or its Echo. The orb is not used up.
- The Echo has a **lair of its own** per team (`king_black_dragon_echo`), the same lair. One timer
  runs both lairs; the exit lever and logging out go to the right one. It comes back 16 ticks
  (scaled by the respawn speed) after a kill, as the normal dragon does.

## Its look

- Made from the cache's unused Clan Cup copy (`clancup_king_dragon` 6502: the same models and
  anims as `king_dragon`), renamed "King Black Dragon (Echo)" and given the Echo's own model from
  Raging Echoes, 55554, which the cache still has though no npc uses it: the dragon's five parts as
  one model in slate navy, cyan and magenta on its skeleton (2026-11-28; it replaced 13 recolour
  pairs).
- Its black dragons are the cache's `black_dragon_echokbd` (14146), already recoloured pale blue
  and cyan in the cache, with a black dragon's stats (227, 190 hitpoints). Their breath is the
  cache's `dragon_ranged_echo_attack`, the one echo effect it kept. The Echo's own breaths use the
  dragons' normal effects (fire, lightning, ice, venom and corrupting projectiles), the Kalphite
  Queen (Echo)'s lightning (`echo_akkha_lightning`) for the electricity on the ground, and Vorkath's
  acid pool (`vorkath_acid`) for the pools of venom.

## The fight

Stats are the wiki's: 840 hitpoints, combat 414, 300 Attack, Strength and Defence, 252 Magic, 1
Ranged; stab 60, slash 90, crush 90, magic 80, ranged 70 (light and standard 70, heavy 50); 50%
water weakness. It **never bites**. It walks after its target until it is within 8 tiles, then
breathes every 4 ticks (3 enraged), one of five breaths at random, each aimed at the tile the target
stands on as it breathes (it lands when the projectile does):

- **Dragonfire**: a slow fireball. Every tile of an X where it lands (the middle and the four
  diagonals; out to two tiles, nine tiles, enraged) burns like the King Black Dragon's fire: up to
  65 unprotected, 15 with a shield, nothing with a shield and antifire.
- **Shocking**: whoever is on the cross (the middle and its four neighbours) as it lands is hurt
  like the King Black Dragon's special breaths; the electricity stays 3 ticks (12 enraged) and every
  tick drains 7 from every stat but Hitpoints of whoever stands on it.
- **Icy**: whoever is on the tile is hurt like the special breaths and frozen for 8 ticks.
- **Toxic**: whoever is on the tile is hit for up to 15 (not dragonfire, so the ward does not stop
  it) and envenomed; it erupts into 5 pools of venom on floor tiles up to 4 away (two eruptions, 10
  pools, enraged). A pool lasts 16 ticks and envenoms whoever stands in it.
- **Corrupting**: pink fire that follows its target (not a tile): the King Black Dragon's fire, and
  every prayer turned off.

**At half its hitpoints** (the hit that gets it there stops at exactly 420) it says "Rise, my
brood!", becomes immune to damage and summons four black dragons, two in the south of the lair and
two in the north. They bite next to a player and breathe from up to 8 tiles further away; a player
who comes within 2 tiles is chased to be bitten. The Echo's dragonfire hurts the dragons in its X
(20-40) and its electricity every tick they stand in it (10-20). Once all four are dead it says
"Graaaah!", can be hurt again and is **enraged**.

Players in a team: its target is the one it is after; every breath on a tile hurts anyone on it.

## Drops and tasks

- Its table is osrs.toml's "Echo King Black Dragon" (the King Black Dragon's table plus the
  thunder khopesh and the thousand-dragon ward at 1 in 25 each), attached to `clancup_king_dragon`.
- **The 50th kill** gives each unique the player has not had (`EchoPromises.KING_BLACK_DRAGON`, varps
  `isle_echo_kbd_kills` 65117, `isle_echo_kbd_khopesh` 65116, `isle_echo_kbd_ward` 65115).
- `EchoBosses` bit 6: it counts for "Kill 1/2/3 unique Echo Bosses", "Kill 25/75 Echo Bosses" and
  the mastery tasks, and (by name) not for the King Black Dragon's own kill task or kill count.
  Raging Echoes had no task of its own for it.

## The uniques

- **Thunder khopesh** (cache stats: +65 stab, +110 slash, +100 strength, speed 4). Passive: a
  standard attack whose accuracy roll succeeds has a 1 in 5 chance to summon a lightning bolt at the
  middle of the target; 2 ticks later it strikes every attackable npc then in the 3x3 round that tile
  for 0 to half the player's max hit (no accuracy roll, no experience; in PvP only the target). The
  rest of the swing is the standard melee attack, combat mastery echoes included. **Special
  (Lingering Lightning, 50%)**, changed to the Raging Echoes numbers: two hits with +50% max hit; if
  either lands, a bolt of up to 225% of the max hit (it was the plain max hit and gave xp before).
- **Thousand-dragon ward** (cache stats). Its wearer is immune to: dragonfire of every kind the
  isle has (every `Breath`, Cerberus' lava pools included) but not a drake's; the icy breath's
  freeze (the King Black Dragon's, its Echo's, Vorkath's); poison (`PlayerPoison`, PvP poison too);
  venom (`PlayerVenom`). It does not stop the Echo's toxic glob damage (wiki), its electricity's
  drain, or the corrupting breath's prayer disable. The isle has none of the other things on the
  wiki's list (swamp decay, disease, desert heat, chill, Nex's ice prison, the Karuulm floor, poison
  gas clouds), so there is nothing more to stop.

## Guesses (the wiki is silent)

- Its breath range (8 tiles), its first breath 4 ticks after it appears, and an even 1 in 5 chance
  for each breath.
- The freeze (8 ticks, "several seconds"), the toxic glob's own hit (up to 15), the pools' 16 ticks.
- The shocking breath's impact damage (the special breaths' numbers) and whether the drain also
  hits Hitpoints (it does not here); the corrupting breath's damage (the plain fire's numbers).
- The damage its breaths do to its black dragons; where the dragons appear; the 2-tile range at
  which they start chasing.
- The black dragons' breath range (8) and one breath in three next to the target.
- The bolt of the khopesh strikes 2 ticks after it is summoned, at most 9 npcs.
- Its lines ("Rise, my brood!", "Graaaah!") and messages are made up.
- The projectile flights (`echo_kbd_breath`, `echo_kbd_fireball`).

## Needs `packCache`

- `EchoKbdNpcEdits` (name, stats, the Echo's model on `clancup_king_dragon`; the black dragons' mode),
  `npcs.toml` for it, `DragonNpcEdits` (the black dragons' breath range).
- Varps 65115-65117 (`varp.sym`), projanims 46-47 (`projanim.sym`).

## Client checklist

- [ ] With the orb the lever asks; the Echo stands in its own model, moving without twisting.
- [ ] Each breath's projectile and where it lands: the fire's X, the electricity's cross (and how
      long it shows), the ice, the venom glob and its pools, the pink fire on the player.
- [ ] Walking off the aimed tile avoids the four tile breaths; the corrupting one follows.
- [ ] At half: the shout, four black dragons in the corners, 0s on the Echo while they live;
      their bite and their breath (`dragon_ranged_echo_attack`); the Echo's fire hurting them.
- [ ] Enraged: faster breaths, the 5x5 X, the long electricity, two eruptions.
- [ ] Kill 50 gives both uniques; tasks 1790-1792 and 1796's progress.
- [ ] The khopesh's bolt on a hit now and then; the special's two hits and big bolt.
- [ ] The ward: no burn message damage, no freeze, no poison or venom.
