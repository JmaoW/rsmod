// The Nest RSPS content tracker data.
//
// Edit this file to update the tracker. Each item has:
//   name      what it is
//   priority  "P0" (the event can't run without it), "P1" (much better with it), "P2" (only if time)
//   built     0-100, see the scale on the tracker page (0 / 25 / 50 / 75 / 90 / 100)
//   tested    "no", "issues" or "passed"  (set by Jamie only)
//   issue     what went wrong when tested (only when tested is "issues")
//   about     one or two lines for players: what it is and what's in it
//   left      what's still to build (empty when nothing)
//   doc       build notes in the repo's docs/ folder (optional)
//
// This is a .js file rather than .json so the page also works when opened straight from disk.

window.ISLE_CONTENT = {
  updated: "2026-12-14",
  sections: [
    {
      id: "skills",
      name: "Skills",
      blurb: "Every skill can be trained on the isle and is useful for something else.",
      items: [
        { name: "Attack", priority: "P0", built: 100, tested: "no", about: "Trained on the monsters spawned across the isle and its dungeons.", left: "" },
        { name: "Strength", priority: "P0", built: 100, tested: "no", about: "Trained on the monsters spawned across the isle and its dungeons.", left: "" },
        { name: "Defence", priority: "P0", built: 100, tested: "no", about: "Trained on the monsters spawned across the isle and its dungeons.", left: "" },
        { name: "Hitpoints", priority: "P0", built: 100, tested: "no", about: "Trained alongside every combat style.", left: "" },
        { name: "Ranged", priority: "P0", built: 100, tested: "no", about: "Bows, crossbows, thrown weapons and chinchompas. Ammo comes from Fletching and Hunter.", left: "" },
        { name: "Magic", priority: "P0", built: 90, tested: "no", about: "All four spellbooks: standard, Ancient, Lunar and Arceuus, with combat spells, alchemy, teleports to places on the isle and team spells that target your teammate. The Altar of the Occult south of the lobby switches spellbook for free, and Teleport to House takes you to your team's house.", left: "Farming and Hunter spells are left out on purpose. Tele Block and Teleport to Target are switched off.", doc: "isle_of_souls_magic_plan.md" },
        { name: "Prayer", priority: "P0", built: 100, tested: "no", about: "Bury bones, normal and chaos altars, the chapel in your team's house, every prayer unlocked from the start.", left: "", doc: "isle_of_souls_prayer_plan.md" },
        { name: "Mining", priority: "P0", built: 100, tested: "no", about: "Ores, gems and essence, plus the Mining Guild.", left: "" },
        { name: "Smithing", priority: "P0", built: 100, tested: "no", about: "Smelting at furnaces and smithing at anvils on the real interfaces.", left: "" },
        { name: "Woodcutting", priority: "P0", built: 100, tested: "no", about: "Trees across the isle; logs feed Firemaking and Fletching.", left: "" },
        { name: "Firemaking", priority: "P0", built: 100, tested: "no", about: "Light fires anywhere; cook on them.", left: "" },
        { name: "Fishing", priority: "P0", built: 90, tested: "no", about: "Fishing spots around the isle supplying Cooking.", left: "Dark crabs and anglerfish are not in yet." },
        { name: "Cooking", priority: "P0", built: 100, tested: "no", about: "Every cooked food on the wiki list, pies, pizzas, cakes, stews, potato toppings and wine.", left: "", doc: "isle_of_souls_food_plan.md" },
        { name: "Fletching", priority: "P0", built: 90, tested: "no", about: "Every wiki recipe: shafts, bows, crossbows, arrows, bolts, darts, javelins and tips.", left: "The ogre bow is left out. No place to get bowstrings or feathers yet." },
        { name: "Crafting", priority: "P0", built: 90, tested: "no", about: "Gems, leather, dragonhide, jewellery, battlestaves, pottery, glass and more, on the real interfaces. The spinning wheel by the flax field and the potter's wheel by the general store work.", left: "Golem crafting is left out. No loom, pottery oven or tanner on the isle yet, and some materials have no source.", doc: "isle_of_souls_crafting_plan.md" },
        { name: "Herblore", priority: "P0", built: 90, tested: "no", about: "Cleaning herbs and making 33 potions, from attack potions to super combats, brews and staminas.", left: "No place to get some secondary ingredients yet.", doc: "isle_of_souls_herblore_plan.md" },
        { name: "Runecraft", priority: "P0", built: 100, tested: "no", about: "Essence mine, 14 altars, combination runes, tiaras, pouches and the Abyss through the Mage of Zamorak.", left: "", doc: "isle_of_souls_runecraft_plan.md" },
        { name: "Thieving", priority: "P0", built: 100, tested: "no", about: "23 pickpocket targets, 19 stalls, coin pouches, rogue gear and the dodgy necklace.", left: "", doc: "isle_of_souls_thieving_plan.md" },
        { name: "Agility", priority: "P0", built: 90, tested: "no", about: "The Brimhaven Agility Arena, marks of grace and Grace's graceful shop.", left: "The arena hut on the beach has no floor or roof. Only one place to train.", doc: "isle_of_souls_agility_plan.md" },
        { name: "Hunter", priority: "P0", built: 100, tested: "no", about: "Snares, box traps, deadfalls, net traps, pitfalls, butterflies, implings, falconry and birdhouses.", left: "", doc: "isle_of_souls_hunter_plan.md" },
        { name: "Slayer", priority: "P0", built: 75, tested: "no", about: "Turael, Vannaka and Duradel, real task lists, the rewards shop, superiors and slayer gear rules.", left: "35 of the 82 task types have no monster you can reach on the isle. We still need to choose: add spawns, or remove those tasks.", doc: "isle_of_souls_slayer_coverage.md" },
        { name: "Farming", priority: "P0", built: 90, tested: "no", about: "Your own farm north of the Soul Wars arena: two allotments, flower, herb, bush, tree, fruit tree, cactus and celastrus patches, the big compost bin, and a Hespori patch in a cave beside it. Crops grow 20 times as fast. Sarah's shop, the tool leprechaun and a gardener are there.", left: "The layout and a few numbers are guesses. Needs packCache and a real-client check.", doc: "isle_of_souls_farming_plan.md" },
        { name: "Construction", priority: "P0", built: 90, tested: "no", about: "One player-owned house per team, entered by the portal in the Soul Wars lobby: all 28 rooms and the League hall, every piece of furniture, building mode beside the normal house, the layout viewer, the sawmill operator and estate agent, and working pools, altars, jewellery box, glory, portals, portal nexus, kitchen, workshop and lectern.", left: "No saw can be had on the isle yet. The build, viewer, jewellery box and nexus screens haven't been seen in the game yet. Needs packCache.", doc: "isle_of_souls_construction_plan.md" }
      ]
    },
    {
      id: "bosses",
      name: "Bosses and minigames",
      blurb: "Bosses are fought as a team. Most are in a private instance for your team.",
      items: [
        { name: "Fight Caves", priority: "P1", built: 100, tested: "no", about: "Full 63 waves or a short 8 waves plus Jad, set by the event settings. Fire cape and a pet roll.", left: "", doc: "isle_of_souls_fight_caves_plan.md" },
        { name: "Inferno", priority: "P1", built: 90, tested: "no", about: "Full 69 waves or a short 9-wave version with both Jads and TzKal-Zuk. Pillars, glyph and enrage. Entered by the real pit in Mor Ul Rek's inner city once TzHaar-Ket-Keh has your fire cape; his Exchange trades infernal capes for pet rolls.", left: "Some numbers are guesses and may need tuning. The Mor Ul Rek part needs packCache and a real-client check.", doc: "isle_of_souls_inferno_plan.md" },
        { name: "Zulrah", priority: "P1", built: 90, tested: "no", about: "All four rotations, venom, clouds and snakelings.", left: "Some numbers are guesses and may need tuning.", doc: "isle_of_souls_zulrah_plan.md" },
        { name: "Scurrius", priority: "P1", built: 90, tested: "no", about: "The rat boss in its lair, with phases and rat minions.", left: "Some numbers are guesses and may need tuning.", doc: "isle_of_souls_scurrius_plan.md" },
        { name: "Kalphite Queen", priority: "P1", built: 100, tested: "no", about: "Two forms with the molt between, workers, soldiers and guardians.", left: "", doc: "isle_of_souls_kalphite_queen_plan.md" },
        { name: "Obor and Bryophyta", priority: "P1", built: 100, tested: "no", about: "Team lairs opened with giant and mossy keys, chests, growthlings and Bryophyta's staff.", left: "", doc: "isle_of_souls_giants_plan.md" },
        { name: "Wilderness bosses", priority: "P1", built: 100, tested: "no", about: "Callisto, Artio, Venenatis, Spindel, Vet'ion and Calvar'ion in their lairs, reached through the Escape Caves. Loot goes by damage dealt.", left: "", doc: "isle_of_souls_wilderness_bosses_plan.md" },
        { name: "King Black Dragon", priority: "P1", built: 100, tested: "no", about: "Team lair through a lever in the Revenant Caves, with all four breath attacks.", left: "", doc: "isle_of_souls_king_black_dragon.md" },
        { name: "Dagannoth Kings", priority: "P1", built: 100, tested: "no", about: "All three kings and the spinolyps in a team lair, reached by the ladder on the isle.", left: "", doc: "isle_of_souls_dagannoth_kings.md" },
        { name: "Vorkath", priority: "P1", built: 100, tested: "no", about: "The full fight in a team crater, reached by boat from the isle.", left: "", doc: "isle_of_souls_vorkath.md" },
        { name: "God Wars Dungeon", priority: "P1", built: 100, tested: "no", about: "Kree'arra, General Graardor, Commander Zilyana and K'ril Tsutsaroth with their bodyguards, altars and the ecumenical key. 40 kills to enter a room the first time.", left: "Nex is not included.", doc: "isle_of_souls_godwars_plan.md" },
        { name: "Tombs of Amascut", priority: "P1", built: 90, tested: "no", about: "The full raid for your team: all four paths, the Wardens, invocations and loot points.", left: "Still being polished after playtests.", doc: "isle_of_souls_toa_plan.md" },
        { name: "Theatre of Blood", priority: "P1", built: 90, tested: "no", about: "Normal mode for parties of up to 8 from the real Ver Sinhaza: all six fights, supply chests, the vault and the reward items.", left: "Playtest fixes are going in. Some numbers are guesses; no spectating, scoreboard or Hard Mode.", doc: "isle_of_souls_tob_plan.md" },
        { name: "Chambers of Xeric", priority: "P1", built: 90, tested: "no", about: "Normal and Challenge Mode on the real Mount Quidamortem: random layouts, the full prep layer, every room, the Great Olm and the ancient chest.", left: "Some numbers are guesses (points, gathering, Olm details). Logging out leaves the raid.", doc: "isle_of_souls_cox_plan.md" },
        { name: "The Gauntlet", priority: "P1", built: 75, tested: "no", about: "Normal and Corrupted, as a duo: gathering, crystal tools, cooking, potions and the Hunllef.", left: "A list of open questions to work through (looks, scoreboard text, overlays).", doc: "isle_of_souls_gauntlet_issues.md" },
        { name: "Fortis Colosseum", priority: "P1", built: 90, tested: "no", about: "As a duo, with all 14 modifiers and Sol Heredit at the end.", left: "Some numbers are guesses and may need tuning.", doc: "isle_of_souls_colosseum_plan.md" },
        { name: "Cerberus", priority: "P1", built: 90, tested: "no", about: "The full fight in a team lair behind the Key Master's winches, reached from the Taverley Dungeon. Crystal boots and infernal tools can be made.", left: "Some numbers are guesses.", doc: "isle_of_souls_cerberus.md" },
        { name: "Grotesque Guardians", priority: "P1", built: 100, tested: "no", about: "Raulyn in the Slayer Tower Basement takes players into the sealed Slayer Tower (all floors, stairs, chains, monsters); a brittle key from gargoyles unlocks the roof for good; 75 Slayer. Team roof, the Cloister Bell with a cutscene and Quick-start, the full four-phase fight with rock hammer finishes, drops, Noon, granite items and guardian boots, tasks.", left: "Special-attack timings and the prison flame are guesses. Needs packCache and a real-client check.", doc: "isle_of_souls_grotesque_guardians.md" },
        { name: "Thermonuclear smoke devil", priority: "P1", built: 90, tested: "no", about: "The wiki fight in a team lair behind the crevice in the Smoke Devil Dungeon, with its four smoke devils and a smoky lair.", left: "The smoke numbers are guesses.", doc: "isle_of_souls_thermonuclear_smoke_devil.md" },
        { name: "Hespori", priority: "P2", built: 90, tested: "no", about: "The wiki fight in a cave of your own beside the farm: grow a seed, dig at it, kill the buds, beware the entangle; clear the dead plant for 12,600 XP and the drops. Hespori seeds come from farming.", left: "The entangle timing is a guess. Needs a real-client check.", doc: "isle_of_souls_hespori.md" },
        { name: "Kraken", priority: "P2", built: 90, tested: "no", about: "The full fight in a team pool behind the crevice in Kraken Cove (87 Slayer): four tentacles, then the Kraken, magic only. Tridents (charged with combination runes, the rune pouch, or from the bank with Configure-Charges), the abyssal tentacle (two can be combined) and Lieve's enhancement.", left: "Trident charges still work in dangerous PvP. Needs packCache and a real-client check.", doc: "isle_of_souls_kraken.md" },
        { name: "Corporeal Beast", priority: "P2", built: 90, tested: "no", about: "The full fight in a team lair through a cave in the Revenant Caves: three spells, the stomp, the dark energy core, the damage overlay. Spirit shields can be made.", left: "The melee type and the stunned core's drain rate are guesses. Needs a real-client check.", doc: "isle_of_souls_corporeal_beast.md" },
        { name: "Alchemical Hydra", priority: "P2", built: 90, tested: "no", about: "The full fight in a team chamber behind the Alchemical door in the Karuulm Slayer Dungeon (95 Slayer): four forms, vents, poison, lightning and fire. Ring pieces in order, lance, gloves, boots, bonecrusher, Hydra slayer helmet, the dungeon's heat.", left: "A few messages are guesses. Needs a real-client check.", doc: "isle_of_souls_alchemical_hydra.md" },
        { name: "Barrows", priority: "P2", built: 90, tested: "no", about: "The real hill by boat from the isle: six brothers, crypts, the tunnels with the puzzle, the chest and its reward screen. A run of your own per player.", left: "Dharok's scaling and the creatures' stats are approximate; the puzzle and reward screens need a real-client check.", doc: "isle_of_souls_barrows.md" }
      ]
    },
    {
      id: "echoes",
      name: "Echo bosses",
      blurb: "Harder versions of normal bosses, reached with the echo orb the normal boss drops.",
      items: [
        { name: "Kalphite Queen (echo)", priority: "P1", built: 90, tested: "no", about: "The Raging Echoes fight in a chamber of its own, down the rope while carrying the Desert echo orb (a queen drop): both forms, magic decided as it lands, a piercing spine for standing off, a charge bar and lightning specials, no workers. Wears the Echo's own models from the game files. Drops the Drygore blowpipe (loads darts, double accuracy roll), always on the 40th kill.", left: "Timings, spacing, movement, special and molt corrected from Raging Echoes recordings (2026-11-30); the airborne line's exact tiles and the sounds are not. Needs a real-client check.", doc: "isle_of_souls_echo_kalphite_queen.md" },
        { name: "King Black Dragon (echo)", priority: "P1", built: 90, tested: "no", about: "The Raging Echoes fight in a lair of its own, through the Revenant Caves lever while carrying the Wilderness echo orb (a King Black Dragon drop): five breaths aimed at your tile (an X of fire, a cross of electricity that drains stats, a freeze, venom pools, prayer-disabling fire), four black dragons and immunity at half, then an enrage. Wears the Echo's own model from the game files. Drops the thunder khopesh (lightning passive) and the thousand-dragon ward (dragonfire, freeze, poison and venom immunity), both always on the 50th kill.", left: "Breath damage to its dragons, the freeze and venom timings and its breath range are guesses. Needs a real-client check.", doc: "isle_of_souls_echo_kbd.md" },
        { name: "Dagannoth Kings (echo)", priority: "P1", built: 90, tested: "no", about: "The Raging Echoes fight in a lair of its own, down the Kings' ladder while carrying the Fremennik echo orb (a drop of each king): one 1,800 hitpoint pool for the three, all on one player on a 5-tick cycle, rotating triple prayers, prayers moving on after each 250 damage with a spinolyp volley, enraged at 350 with poison every cycle; pools stay until the kill, max hits Rex 26, Prime 50, Supreme 26. Each Echo king wears its own model from the game files. Each king drops its own table; the top damage rolls the amulet of the monarchs and the emperor ring, both always on the 50th kill.", left: "Timings, prayer changes, volleys, enraged poison and respawn corrected from Raging Echoes recordings (2026-11-30). Needs a real-client check.", doc: "isle_of_souls_echo_dagannoth_kings.md" },
        { name: "Corrupted Hunllef (echo)", priority: "P1", built: 90, tested: "no", about: "The Raging Echoes fight, chosen at either Gauntlet entrance with the Tirannwn echo orb (every Corrupted chest), as a duo. No gathering: perfected kit, triple prayer broken by the crystal dagger, double hits every 4 ticks, prayer inversion, its own chasing tornadoes and route tornadoes, recorded floor patterns. Wears the Echo's own model from the game files. Drops the crystal blessing (melee gets the crystal armour bonus), always on the 30th kill.", left: "Corrected from Raging Echoes recordings (hits, inversion, route tornadoes, the dagger) and later-league timings (attack cycle, floor, summons) on 2026-11-30. The hit-chance reading and sounds are ours. Needs a real-client check.", doc: "isle_of_souls_echo_hunllef.md" },
        { name: "Sol Heredit (echo)", priority: "P1", built: 90, tested: "no", about: "The Raging Echoes fight, through the Colosseum tunnel while carrying the Varlamore echo orb (from beating Sol). Wave 12 alone, in the Echo's own model from the game files, sand from the start, healing totems, crystals that follow you. Drops the Sunlight spear and Sunlit bracers.", left: "Totem and crystal numbers are guesses. The bracers' healing passive is not built. Needs a real-client check.", doc: "isle_of_souls_echo_sol.md" },
        { name: "Cerberus (echo)", priority: "P2", built: 90, tested: "no", about: "The Raging Echoes fight in a lair of its own, through a winch while carrying the Asgarnia echo orb (a Cerberus drop). Wears the Echo's own model from the game files. Drops the dogsword, always on the 50th kill.", left: "Some numbers are guesses. Needs a real-client check.", doc: "isle_of_souls_echo_cerberus.md" },
        { name: "Grotesque Guardians (echo)", priority: "P2", built: 90, tested: "no", about: "The Raging Echoes fight on a roof of its own, through the roof entrance while carrying the Morytania echo orb (a Guardians drop): Dusk (Echo) waiting on arrival (flame cone, orbs, trample), Dawn (Echo) below 90% and Definitely Not Dusk below 65% with single-tile stuns, and from a third a leap and lines of fire. Wears the echo models from the game files. Drops the gloves of the damned (doubles Dharok's, Torag's and Ahrim's set effects), always on the 50th kill.", left: "Timings, shapes, thresholds and phase-2 damage taken from the later league's recordings (the user's call, 2026-11-30): Raging Echoes' may differ. Only three Barrows set effects exist to double. Needs a real-client check.", doc: "isle_of_souls_grotesque_guardians.md" },
        { name: "Thermonuclear smoke devil (echo)", priority: "P2", built: 90, tested: "no", about: "The Raging Echoes fight in a lair of its own, through the crevice while carrying the Kandarin echo orb (a boss drop): resonance tiles, 12-orb cycles, a distance special, a prayer against your last style. Wears the Echo's own model from the game files, crystals and all. Drops the devil's element, always on the 50th kill.", left: "Timings, pool tiles and the pool/prayer rules are from tsps's Leagues VI recording (2026-11-30). Needs a real-client check.", doc: "isle_of_souls_echo_thermy.md" },
        { name: "Hespori (echo)", priority: "P2", built: 90, tested: "no", about: "The Raging Echoes fight, chosen at the cave with the Kourend echo orb: 14 flowers that pray against melee or ranged and magic, a prayer-checked magic hit, quarter seed bursts. Wears the Echo's own model from the game files. Drops Nature's reprisal (a three-style weapon), always on the 30th kill.", left: "Flower spots and the seed bomb are guesses. Needs a real-client check.", doc: "isle_of_souls_hespori.md" }
      ]
    },
    {
      id: "relics",
      name: "Relics",
      blurb: "Pick one relic per tier as your team's points grow. All 8 tiers can be unlocked.",
      items: [
        { name: "Tier passives", priority: "P0", built: 100, tested: "no", about: "XP multipliers, boosted drop rates, no run drain at tier 1, double combat XP and more as tiers unlock.", left: "" },
        { name: "Power Miner (tier 1)", priority: "P0", built: 100, tested: "no", about: "Extra mining success, ore sent to the bank, rocks last longer. Comes with the echo pickaxe.", left: "" },
        { name: "Lumberjack (tier 1)", priority: "P0", built: 100, tested: "no", about: "Extra woodcutting success and logs sent to the bank. Comes with the echo axe.", left: "" },
        { name: "Animal Wrangler (tier 1)", priority: "P0", built: 100, tested: "no", about: "Traps never fail, faster box traps with double chinchompas, jars never break.", left: "" },
        { name: "Corner Cutter (tier 2)", priority: "P0", built: 100, tested: "no", about: "Agility always succeeds, double laps, bonus XP, and Sage's greaves give XP while running.", left: "" },
        { name: "Friendly Forager (tier 2)", priority: "P0", built: 100, tested: "no", about: "Find herbs while mining, woodcutting, fishing and hunting.", left: "" },
        { name: "Dodgy Deals (tier 2)", priority: "P0", built: 100, tested: "no", about: "Pickpocket everyone nearby at once, never fail, noted loot, triple coin pouches.", left: "" },
        { name: "Clue Compass (tier 3)", priority: "P0", built: 90, tested: "no", about: "Teleport to any boss, raid or minigame, or into any slayer dungeon, with a last-destination option. Free, no cooldown, works anywhere.", left: "Needs packCache and a real-client check (item options and relic text)." },
        { name: "Bank Heist (tier 3)", priority: "P0", built: 90, tested: "no", about: "Teleport to any bank you can reach from the isle, with a last-destination option. Free, no cooldown, works anywhere.", left: "Needs packCache and a real-client check (item options and relic text)." },
        { name: "Fairy's Flight (tier 3)", priority: "P0", built: 90, tested: "no", about: "Teleport to the isle's skilling spots (mines, trees, fishing shores, hunter spots, the farm and more), with a last-destination option. Free, no cooldown, works anywhere.", left: "Needs packCache and a real-client check (item options and relic text)." },
        { name: "Golden God (tier 4)", priority: "P0", built: 100, tested: "no", about: "Free, stronger alchemy, kept items, offering coins for prayer XP and noted shop buys.", left: "" },
        { name: "Reloaded (tier 4)", priority: "P0", built: 100, tested: "no", about: "Pick one extra relic from tiers 1 to 3.", left: "" },
        { name: "Equilibrium (tier 4)", priority: "P0", built: 100, tested: "no", about: "Bonus XP the more even your skills are.", left: "" },
        { name: "Production Master (tier 5)", priority: "P0", built: 100, tested: "no", about: "Every production job finishes in one go.", left: "" },
        { name: "Treasure Arbiter (tier 5)", priority: "P0", built: 100, tested: "no", about: "Clue-dropping monsters and impling jars give clues at least 1 time in 15, geodes, nests and bottles turn up 10 times as often, and caskets always roll the most rewards.", left: "" },
        { name: "Slayer Master (tier 5)", priority: "P0", built: 100, tested: "no", about: "Always counts as on task, free slayer perks and shop, bonus XP on every 100th kill.", left: "" },
        { name: "Total Recall (tier 6)", priority: "P0", built: 100, tested: "no", about: "A crystal that saves a spot and takes you back to it. Doesn't work inside instances.", left: "" },
        { name: "Banker's Note (tier 6)", priority: "P0", built: 90, tested: "no", about: "Note and un-note items anywhere.", left: "How the toggle option works is a guess." },
        { name: "Pocket Workshop (tier 7)", priority: "P0", built: 90, tested: "no", about: "Set up a furnace, anvil, range, spinning wheel, sawmill operator or altar beside you anywhere. Stations work twice as fast and use your bank for materials and products; only your team can use them. Replaces Pocket Kingdom.", left: "Needs packCache and a real-client check (item options, relic text, the stations' look).", doc: "isle_of_souls_pocket_workshop_plan.md" },
        { name: "Grimoire (tier 7)", priority: "P0", built: 100, tested: "no", about: "The arcane grimoire swaps your spellbook any time.", left: "" },
        { name: "Overgrown (tier 7)", priority: "P0", built: 100, tested: "no", about: "The isle's own version: crops never get diseased or die, seeds are saved 75% of the time, and grown patches harvest themselves into the team bank and replant with ultracompost.", left: "" },
        { name: "Specialist (tier 8)", priority: "P0", built: 100, tested: "no", about: "Special attacks cost 20%, hit twice as accurately and refund energy.", left: "" },
        { name: "Guardian (tier 8)", priority: "P0", built: 90, tested: "no", about: "A guardian follower that fights beside you, using the style your target is weakest to. It can summon itself when you're attacked, and its settings are kept.", left: "Its look, stand and walk still need checking in the game client. Needs packCache." },
        { name: "Last Stand (tier 8)", priority: "P0", built: 90, tested: "no", about: "Survive a killing blow on 1 Hitpoint with boosted stats; for 16 ticks nothing heals you, a red bar fills with your damage, then you heal by it.", left: "The red bar hasn't been seen in the game client yet." },
      ]
    },
    {
      id: "combat",
      name: "Combat",
      blurb: "How fighting works: monster attacks, special attacks, masteries and gear effects.",
      items: [
        { name: "Monster combat", priority: "P0", built: 100, tested: "no", about: "Monsters use melee, ranged and magic, can hit both teammates, and the whole world is multi-combat.", left: "", doc: "isle_of_souls_npc_combat.md" },
        { name: "Drop tables", priority: "P0", built: 100, tested: "no", about: "Real drop tables for 1,645 monsters, with boosted rates for wiki-listed drops and rare-drop announcements.", left: "", doc: "isle_of_souls_drops.md" },
        { name: "Combat masteries", priority: "P0", built: 100, tested: "no", about: "All 18 melee, ranged and magic masteries plus the 6 passives. Each mastery task gives 2 points.", left: "" },
        { name: "Special attacks", priority: "P1", built: 90, tested: "no", about: "Every weapon with a special attack in this game version (268).", left: "A few numbers are guesses. The moon sets' set effects aren't built.", doc: "isle_of_souls_special_attacks.md" },
        { name: "Toxic blowpipe", priority: "P1", built: 90, tested: "no", about: "Made from a tanzanite fang with Fletching; loaded with darts and Zulrah's scales, venom, scale and dart pick-up. The Drygore blowpipe from the Kalphite Queen (echo) works the same way.", left: "The bolt pouch and Dizana's quiver's second slot are left out." },
        { name: "Rune pouch", priority: "P1", built: 90, tested: "no", about: "Fill it with three kinds of rune (four in the divine pouch) and cast from it. A panel beside the bank with four loadouts, and a Rune-picking setting that puts picked-up runes straight in it.", left: "Not emptied on a PvP death yet. Needs packCache and a real-client check.", doc: "isle_of_souls_rune_pouch.md" },
        { name: "Autocast", priority: "P1", built: 100, tested: "no", about: "Choose an autocast spell from the combat tab.", left: "" },
        { name: "Dragonfire", priority: "P1", built: 90, tested: "no", about: "Wiki protection rules for shields, potions and prayer.", left: "Some numbers are guesses.", doc: "isle_of_souls_dragonfire.md" },
        { name: "Enchanted bolts and poison", priority: "P1", built: 90, tested: "no", about: "All 10 gem bolt effects, enchanting bolts with magic, and poison against players.", left: "The bolt enchanting menu hasn't been seen in the game yet.", doc: "isle_of_souls_enchanted_bolts.md" },
        { name: "Equip requirements", priority: "P1", built: 90, tested: "no", about: "Metal armour and weapons, tools, (t), (g) and other variants and slayer helmets need their real levels to wear, as in the main game.", left: "Salamanders and the black mask, and quest requirements, aren't checked. Needs packCache." },
        { name: "Revenant weapons", priority: "P1", built: 100, tested: "no", about: "Craw's bow, Viggora's mace, Thammaron's sceptre, their upgrades and the bracelet of ethereum, charged with ether.", left: "", doc: "isle_of_souls_revenant_weapons_plan.md" },
        { name: "Global supplies", priority: "P1", built: 90, tested: "no", about: "So the day is spent fighting: rare stockpiles of 50 raw fish or 50 herb kits from monster kills (about one per 25,000 damage), extra supplies from bosses and a crate every 10 boss kills, and Nurse Milo's ration of sharks and restores every hour you play.", left: "The rates are first guesses for tuning. Needs packCache and a real-client check.", doc: "isle_of_souls_global_supplies.md" },
        { name: "PvP zones", priority: "P1", built: 100, tested: "no", about: "Areas where players can fight each other, switched on or off per area.", left: "", doc: "isle_of_souls_pvp_plan.md" },
        { name: "Monster animations", priority: "P1", built: 75, tested: "no", about: "Monsters use their own block animations instead of a human one.", left: "Some monsters still use the wrong attack or death animation." },
        { name: "Demonic gorillas", priority: "P2", built: 50, tested: "no", about: "The real fight in the Crash Site Cavern: all three styles, switching style after missing, switching protection prayer after taking damage, and the boulder.", left: "Not tried in a test server or the client yet. Verac's and other prayer-piercing weapons don't pierce. Needs packCache." }
      ]
    },
    {
      id: "world",
      name: "World",
      blurb: "The isle itself: monsters, dungeons, shops, banks and places.",
      items: [
        { name: "Monster spawns", priority: "P0", built: 100, tested: "no", about: "22,700 monsters placed across the world as in the real game.", left: "", doc: "isle_of_souls_npc_spawns.md" },
        { name: "Monster types", priority: "P1", built: 100, tested: "no", about: "Undead, demon, dragon and other types set, so slayer gear and salve amulets work.", left: "", doc: "isle_of_souls_npc_attributes.md" },
        { name: "Dungeons", priority: "P1", built: 75, tested: "no", about: "22 dungeons reached from the isle, including Taverley, Brimhaven, the Catacombs, Kalphite Lair, Karuulm and the Hespori cave, plus the sealed Slayer Tower through Raulyn.", left: "Some doors, gates and dungeon obstacles still don't work.", doc: "isle_of_souls_dungeons_plan.md" },
        { name: "Revenant Caves", priority: "P1", built: 100, tested: "no", about: "All 30 revenants placed from the wiki map.", left: "" },
        { name: "Shops", priority: "P0", built: 60, tested: "no", about: "General store (with vials), Aubury's rune shop, the Mage of Zamorak, Mining Guild shops, Grace's shop, Sarah's farming shop and the TzHaar Tokkul shops in Mor Ul Rek.", left: "Skill supply shops and a final money plan." },
        { name: "Banks, bank chests and deposit boxes", priority: "P0", built: 100, tested: "no", about: "Bank chests and 19 deposit boxes across the isle, all using your team's shared bank. Configure-Charges, placeholders and examine work in the bank.", left: "" },
        { name: "Starter tools", priority: "P0", built: 100, tested: "no", about: "Places on the isle to get a pickaxe, axe and hammer, a general store and a furnace.", left: "", doc: "isle_of_souls_starter_objects.md" },
        { name: "Mining Guild", priority: "P1", built: 100, tested: "no", about: "Ladder entrance, golden nuggets, prospector gear and the guild shops.", left: "" },
        { name: "Crumbling Tower", priority: "P2", built: 100, tested: "no", about: "Stairs, trapdoor and basement ladder work.", left: "" },
        { name: "Mor Ul Rek inner city", priority: "P1", built: 100, tested: "no", about: "Hot vent doors that let you in with a fire cape (or once you've given one up), TzHaar-Ket-Keh and the Inferno pit, TzHaar-Hur-Zal's and TzHaar-Hur-Rin's Tokkul shops and the bankers.", left: "Needs packCache and a real-client check.", doc: "isle_of_souls_inferno_plan.md" },
        { name: "The farm", priority: "P0", built: 90, tested: "no", about: "The clearing north of the Soul Wars arena with every Farming patch, a fountain, Sarah, the tool leprechaun and gardener Alain.", left: "The layout is a first guess, to move about in game.", doc: "isle_of_souls_farming_plan.md" },
        { name: "Soul Wars lobby", priority: "P0", built: 100, tested: "no", about: "New players, respawns and home teleport land in the lobby graveyards. Barriers and portals work.", left: "" },
        { name: "Altar of the Occult", priority: "P1", built: 100, tested: "no", about: "An animated altar south of the lobby that switches your spellbook for free.", left: "Needs packCache for its options." },
        { name: "Character creator and Makeover Mage", priority: "P1", built: 90, tested: "no", about: "New players design their character before they start; the Makeover Mage in the lobby changes it later. Looks are saved.", left: "Needs packCache and a real-client check." },
        { name: "Travel NPCs", priority: "P1", built: 100, tested: "no", about: "The Mysterious Stranger (Theatre of Blood), the Mountain Guide (Chambers of Xeric) and Minimus (Fortis Colosseum) on the isle take you to the raids and back. They, Raulyn and the Abyss's Dark Mage have a Travel option that skips the talk.", left: "" },
        { name: "Guide NPC or sign", priority: "P1", built: 0, tested: "no", about: "Planned: something on the isle that explains the league and teams.", left: "All of it." },
        { name: "Hide the Areas button", priority: "P2", built: 0, tested: "no", about: "The whole isle is open from the start, so the Leagues Areas screen isn't needed.", left: "Try hiding it; leave it if that's too much work." }
      ]
    },
    {
      id: "progress",
      name: "Tasks and progression",
      blurb: "Tasks earn your team League Points, which unlock relic tiers. Team tasks decide who wins.",
      items: [
        { name: "Team tasks", priority: "P0", built: 90, tested: "no", about: "111 team tasks (easy, medium and hard); only the first player to complete each one earns its points, for their team. Team points decide the standings; completions are broadcast and listed on the Leaderboards page, which updates itself while the server runs. Admins can complete, add a team to, reopen and restore a task from commands or the admin panel, and every change is logged.", left: "Not tried in the game yet.", doc: "isle_of_souls_race_tasks.md" },
        { name: "Leagues screens", priority: "P0", built: 100, tested: "passed", about: "The Leagues tab, task list, relic picker, task tracker, points and pop-ups.", left: "" },
        { name: "League task list", priority: "P0", built: 80, tested: "no", about: "Raging Echoes tasks that the isle can support, plus new ones for isle content. Grows as content is added.", left: "Check every task can be completed, and add tasks for content still to come." },
        { name: "Relic tier thresholds", priority: "P0", built: 0, tested: "no", about: "How many points unlock each tier.", left: "Set last, from the finished task list and XP rates." },
        { name: "Collection log", priority: "P1", built: 100, tested: "no", about: "The real collection log with kill counts and an overview page, and the chat and pop-up notification setting.", left: "", doc: "isle_of_souls_collection_log_plan.md" },
        { name: "Level-up pop-ups", priority: "P1", built: 90, tested: "no", about: "The level-up chat message, firework and pop-up, which the \"Disable level-up interface\" setting turns off.", left: "Needs packCache and a real-client check. Hunter has no picture in the pop-up." },
        { name: "Pets", priority: "P1", built: 90, tested: "no", about: "All 65 pets as followers with every look, Talk-to conversations, metamorphosis, skilling pets, Probita and her insurance screen.", left: "Guessed: some messages, pet emotes, Probita's spot. Pets with no source on the isle can only be handed out by an admin.", doc: "isle_of_souls_pets_plan.md" },
        { name: "Clue scrolls and caskets", priority: "P1", built: 90, tested: "no", about: "Scroll boxes from monster drops, pickpocketing and impling jars, and geodes, nests and bottles from Mining, Woodcutting and Fishing. Open one for a clue scroll; reading it gives the reward casket straight away (no treasure trails). Real reward tables, rare-reward announcements and 35 tasks.", left: "Watson, mimics and clue nests from birdhouses are left out. The reward screen hasn't been seen in the game yet.", doc: "isle_of_souls_content_plan.md" }
      ]
    },
    {
      id: "ops",
      name: "Event running",
      blurb: "What it takes to run the day itself.",
      items: [
        { name: "Teams", priority: "P0", built: 100, tested: "no", about: "Teams of two sharing tasks, points, loot and rankings, with freeze and announcements.", left: "", doc: "isle_of_souls_teams.md" },
        { name: "Team instances", priority: "P0", built: 100, tested: "no", about: "A private copy of a boss or minigame area for your team.", left: "" },
        { name: "Shared team bank", priority: "P0", built: 100, tested: "no", about: "One bank per team. Both teammates can use it at the same time (an event setting can limit it to one at a time).", left: "" },
        { name: "Leaderboard page", priority: "P0", built: 100, tested: "no", about: "A live web page of team rankings, written by the server.", left: "" },
        { name: "Autosave", priority: "P0", built: 100, tested: "no", about: "Saves every 2 minutes, on key events and on disconnect.", left: "" },
        { name: "Event settings", priority: "P0", built: 100, tested: "no", about: "One file controls cave lengths, respawn speed, PvP areas and more.", left: "" },
        { name: "Admin panel", priority: "P1", built: 90, tested: "no", about: "A page on the server PC to start, stop and restart the server, change event settings while it runs (broadcast to everyone online), manage accounts, take backups and fix team tasks.", left: "Not tried yet with players online (kick, send home, broadcast).", doc: "isle_of_souls_admin_panel_plan.md" },
        { name: "Client launcher", priority: "P0", built: 90, tested: "no", about: "A one-click client that updates itself and restarts when the server's game files change.", left: "Upload the client zip and put its link on the Play page.", doc: "isle_of_souls_client_launcher_plan.md" },
        { name: "Respawn speed", priority: "P1", built: 100, tested: "no", about: "Monsters and resources come back faster for the short event.", left: "" },
        { name: "F-key hotkeys", priority: "P1", built: 100, tested: "no", about: "Default F-keys at login, and rebinding them works and is remembered.", left: "" },
        { name: "Sound and music", priority: "P1", built: 75, tested: "no", about: "Monster, boss, raid, skill and special attack sounds, area music from the main game's music map, and level-up jingles.", left: "Nothing heard in the client yet. Some bosses, doors and skills have no sounds. Needs packCache.", doc: "isle_of_souls_audio_plan.md" },
        { name: "Map editor", priority: "P2", built: 90, tested: "no", about: "An admin wand and commands to place, move and remove objects in game; changes are saved and baked into the map files.", left: "" },
        { name: "RuneLite item prices", priority: "P2", built: 100, tested: "no", about: "The server hands RuneLite a price list, so loot beams and price plugins work.", left: "" },
        { name: "Game settings remembered", priority: "P1", built: 75, tested: "no", about: "Some client settings reset at login. The level-up pop-up, collection log notification, Ammo-picking and Rune-picking settings are remembered.", left: "A real fix so every setting is remembered." },
        { name: "Final XP rates", priority: "P0", built: 0, tested: "no", about: "XP rates for the day, tuned so the best players can max.", left: "Tune down from the testing rates." },
        { name: "Hide dev commands", priority: "P0", built: 75, tested: "no", about: "Players can't use the testing commands. The playtest realm turns dev mode off, so players get no admin rights and passwords are checked.", left: "Set up the event's realm the same way and check nothing slips through." },
        { name: "Reset checklist", priority: "P0", built: 50, tested: "no", about: "Steps to wipe test progress before the event.", left: "Bring the checklist up to date with everything built since.", doc: "isle_of_souls_teams.md" },
        { name: "Dress rehearsal", priority: "P0", built: 0, tested: "no", about: "A full run with at least four players before the day.", left: "Plan and run it." },
        { name: "10-hour soak test", priority: "P0", built: 0, tested: "no", about: "Server left running for 10 hours with players, watching memory and saves.", left: "Plan and run it." },
        { name: "Backups and restart plan", priority: "P1", built: 0, tested: "no", about: "What happens if the server goes down mid-event.", left: "All of it." },
        { name: "Player wiki", priority: "P1", built: 90, tested: "no", about: "This wiki: the Play page, the Leaderboards, the tracker, a page for every skill (Construction included), boss guides and the relics page.", left: "Map pictures for places, and a page for clue scrolls, supplies and shops." },
        { name: "Connection guide", priority: "P2", built: 90, tested: "no", about: "The Play page: download, first start and troubleshooting.", left: "The download link goes in once the client zip is uploaded." }
      ]
    }
  ]
};
