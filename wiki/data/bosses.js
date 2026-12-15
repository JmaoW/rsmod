// The Nest RSPS boss pages: the hand-written half.
//
// The other half (stats, drop tables with league rates, collection log, where each entrance is,
// waves, league tasks) is generated from the game code into bosses-generated.js by
// tools/wiki/gen_bosses.py. Re-run that after changing a boss, its drops or its entrance.
//
// Each page has:
//   id          page address: boss.html?b=<id>, and the key into bosses-generated.js "pages"
//   name        shown name
//   group       "bosses", "raids" or "planned"
//   icons       boss icon keys (wiki/assets/bosses/<key>.png, from tools/wiki/gen_boss_icons.py);
//               leave out for [id]. A page with several fights also shows each fight id's icon, if it has one.
//   tracker     the content tracker rows it takes its build and test state from (data/content.js)
//   built       false for a boss that is not in the league yet (tagged "Not in the league yet")
//   summary     one line for the Bosses page
//   notice      optional warning shown at the top of the page
//   pvp         the event-settings pvp key of the area, so the page says when PvP is on there
//   intro       paragraphs: what it is here
//   getThere    paragraphs: how to get in. {dir:<key>} is replaced by where that landmark is.
//   team        lines: how a team shares it (instance, loot, kill count, respawn)
//   fights      [{id, name, text: [paragraphs], attacks: [{name, text}]}]: one per boss on the page,
//               id = the key into bosses-generated.js "fights"
//   drops       [item, chance] rows, only for pages the generated data has no unique table for
//   echo        {name, tracker, text}: the planned echo version
//   differences lines on what is different from the main game or left out
//   osrs        the OSRS Wiki page
//
// Text may use <b>, <i> and <a> tags. {secs:N} becomes how long N ticks of respawn time take at the
// league's respawn speed ("about 9 seconds"). {zulrahScales}, {toaPaths}, {toaTeamUniques}, {tobCap}, {coxCap} and {nodes}
// come from the event settings.

window.ISLE_BOSSES = {
  updated: "2026-12-14",
  intro: [
    "Bosses are fought as a team: most put your team in a private copy of the lair, so you never wait for another team. Kills count for the whole team's tasks.",
    "Drop rates on these pages are the main game's. Drops marked <b>boosted</b> get the league's relic drop boost on top, shown in their own columns."
  ],
  groups: [
    { id: "bosses", name: "Bosses" },
    { id: "raids", name: "Raids and minigames" },
    { id: "planned", name: "Not in the league yet" }
  ],
  pages: [
    // ------------------------------------------------------------------ bosses
    {
      id: "zulrah", name: "Zulrah", group: "bosses", tracker: ["Zulrah"],
      summary: "The serpent of the shrine: four rotations, three forms, venom, clouds and snakelings.",
      intro: [
        "Zulrah is one snake fighting in three forms. She dives, comes up somewhere else on the shrine in the next form, and works through one of four fixed rotations. All four rotations, the venom clouds, the snakelings and the tail swings are in."
      ],
      getThere: [
        "Board the sacrificial boat, {dir:zulrah_boat}. It takes your team to its own copy of the shrine. Read the Zul-andra teleport scroll beside where you land to leave."
      ],
      team: [
        "Your team gets its own shrine. Zulrah picks one random player per phase and shoots only them.",
        "She comes back in the same shrine for whoever is still inside, with a new rotation. Every kill counts.",
        "Drops land on the tile of the player who killed her (she is in the water)."
      ],
      fights: [
        {
          id: "zulrah", name: "Zulrah",
          text: ["All forms share one pool of 500 hitpoints. She dies at 0 whatever form she is in, and nothing caps the damage you deal."],
          attacks: [
            { name: "Green (serpentine)", text: "Ranged shots, up to 41. Pray Protect from Missiles. Weak to magic." },
            { name: "Blue (tanzanite)", text: "Magic or ranged shots, up to 41. Weak to ranged." },
            { name: "Red (magma)", text: "Two tail swings at the tile you stand on: she turns to face it, and the tail lands about 3 seconds later. Move two tiles away. A hit does 20-30, stuns and throws you back. Prayer does not help." },
            { name: "Venom", text: "One damaging shot in four envenoms you: 6 damage, then 2 more each time, up to 20. There is no antivenom on the isle: an antipoison's protection or a charged serpentine helm stops it, and leaving the shrine cures it." },
            { name: "Venom clouds", text: "3x3 clouds on the platform that hurt 1-4 every tick you stand in them. The first phase of every rotation fills the shrine and leaves the two tips clear." },
            { name: "Snakelings", text: "Orbs that hatch into snakelings (melee or magic, 1 hitpoint). They die after about 40 seconds or with Zulrah." },
            { name: "Jad phase", text: "A green phase on the east or west that alternates ranged and magic, 8-10 attacks. Switch prayer every shot." }
          ]
        }
      ],

      differences: [
        "Melee is not limited to halberds (she is in the water anyway).",
        "The cloud, orb and surfacing tiles come from another server's data, not the main game. They may be a little off.",
        "No antivenom, antidote+ or serpentine helm crafting on the isle.",
        "No quest, deathbank, Konar keys or Combat Achievements."
      ],
      osrs: "Zulrah"
    },
    {
      id: "vorkath", name: "Vorkath", group: "bosses", tracker: ["Vorkath"],
      summary: "The undead dragon of Ungael: acid, the zombified spawn, fireballs and four kinds of dragonfire.",
      intro: [
        "The full Vorkath fight in a crater of your own. He never moves: it is all about the two specials he takes turns with, and dragonfire."
      ],
      getThere: [
        "Use Torfinn's boat, {dir:vorkath_boat}, just east of the Dagannoth Kings' ladder. Climb over the ice chunks at the south of the crater to leave.",
        "Vorkath sleeps in the middle of the crater: <i>Poke</i> him to start. He rises over about 4 seconds and attacks soon after."
      ],
      team: [
        "Your team gets its own crater. He fights whoever poked him, or the nearest player once they are gone.",
        "After a kill he lies down asleep again in the same spot, ready for the next poke. Nobody is sent out.",
        "Drops fall just outside his body, on the side nearest the player who gets them."
      ],
      fights: [
        {
          id: "vorkath", name: "Vorkath",
          text: ["An attack every 5 ticks. After every 6 normal attacks (5 for the first) he uses a special, acid and spawn in turn."],
          attacks: [
            { name: "Melee", text: "Up to 32, only when you are next to him." },
            { name: "Ranged and magic", text: "Up to 32 and 30. Pray Protect from Missiles or Magic." },
            { name: "Dragonfire", text: "Fiery, venomous (always envenoms) and corrupting (turns every prayer off). Up to 80 unprotected. An anti-dragon shield with a super antifire potion takes it to 0." },
            { name: "Fireball", text: "Up to 121 on the tile he aimed at, half next to it. Nothing protects you: a shadow marks the tile, so move." },
            { name: "Acid special", text: "Acid pools fill the crater, then 25 quick shots at the tile you stood on, one a tick (25-41 if you're still there). Keep walking between pools. Acid heals him, and he takes half damage until it ends." },
            { name: "Spawn special", text: "An icy breath freezes you and a zombified spawn lands about 8 tiles away and walks at you. If it reaches you it explodes. Kill it (Crumble Undead kills it in one cast). He takes no damage while it lives." }
          ]
        }
      ],

      differences: [
        "In a team, only the target is frozen or shot at by the acid special; the others can keep attacking (but he is immune during the spawn and halved during acid for everyone).",
        "The fireball's shadow is an isle addition (the main game has none).",
        "The assembler is made from the head on the accumulator, not by Ava. Its upgrades, the jar of decay, Vorki's uses and the turquoise slayer helmet are not in."
      ],
      osrs: "Vorkath"
    },
    {
      id: "kalphite_queen", name: "Kalphite Queen", group: "bosses", tracker: ["Kalphite Queen"],
      summary: "Two forms with the molt between, workers hatching from the cocoons, spines and bouncing magic.",
      intro: [
        "The queen of the Kalphite Lair, in a chamber of your own. She fights in two forms: kill the crawling form, she molts, and you fight the airborne form at full health."
      ],
      getThere: [
        "Go into the Kalphite Lair (entrance {dir:kalphite}) and down to its lowest level. The tunnel there always has a rope: <i>Climb-down</i> takes your team into its chamber. The rope in the chamber takes you back up."
      ],
      team: [
        "Your team gets its own chamber. No health scaling for a second player.",
        "She comes back {secs:50} after a kill for whoever is still inside.",
        "The player who did the most damage gets the drops, rolled at her middle tile."
      ],
      fights: [
        {
          id: "kalphite_queen", name: "Kalphite Queen",
          text: [
            "She waits until someone comes within 12 tiles or hurts her. She attacks every 4 ticks, up to 31.",
            "The <b>crawling form</b> resists magic and ranged; the <b>airborne form</b> resists melee. Drained Defence carries over the molt. During the molt (20 ticks) she can't be attacked.",
            "After 20 minutes in the airborne form she goes back to crawling with the health she has left."
          ],
          attacks: [
            { name: "Melee", text: "Half her attacks next to you. Protect from Melee." },
            { name: "Spines (ranged)", text: "Hit the target and everyone within a tile of them. A spine that rolls damage takes a Prayer point even through Protect from Missiles." },
            { name: "Magic", text: "Bounces from the target to the nearest player within 2 tiles, and on. Protect from Magic." },
            { name: "Workers", text: "Each hit on her (even a 0) has a 1 in 20 chance to hatch a Kalphite worker from a cocoon. Up to 12 at once; each lasts 100 ticks." }
          ]
        }
      ],
      echo: {
        name: "Kalphite Queen (Echo)", tracker: "Kalphite Queen (echo)",
        text: "Built, as she was in Raging Echoes. The Kalphite Queen drops the <b>Desert echo orb</b> (1 in 10, and always by your 10th kill if you have none); carry it and the rope asks which queen you want to face. The Echo has a chamber of her own with no workers, and 561 hitpoints in each form. Her fight follows recordings of the real thing. She walks up to you once, then holds her ground for the rest of the fight. She attacks every 4 ticks (5 after a magic attack), and her ranged and magic never miss, but the right protection prayer stops them. Magic never comes twice in a row: crawling it comes after 1 to 3 other attacks, airborne after 2 to 4. It lands 3 ticks after she casts and is decided then, so you can switch to Protect from Magic while it flies; if it lands on you without that prayer it hits up to 49 and drains 10 Prayer. Crawling, she uses melee (up to 38) while you stand beside her; anywhere else she punishes you with a spine that goes through prayer (up to 33). Airborne, she fires spines (up to 35) and punishes you beyond 7 tiles. A yellow bar under her health bar fills over 24 ticks from her first attack; when it is full she screeches <i>Bzzzz!</i> and calls lightning (12 to 33 a tile, through prayer). Crawling: five casts 2 ticks apart, each striking 2 ticks later, round her (4 tiles out), under her, round her, under her, round her: stand under her, then step out, then back. Airborne: six 3-wide lines, 3 ticks apart, each from her middle to 5 tiles past you, shadowed 2 ticks before they strike: step out of the shadow, or stand on the tile in her middle. When her first form falls she leaves her shed legs behind. She drops the <b>Drygore blowpipe</b> (1 in 20, and always on your 40th kill if you have not had one) and also rolls the normal queen's table. Use darts on the blowpipe to load it (any unpoisoned darts, one kind at a time); it needs no Ranged level, fires a dart a shot, and rolls its accuracy twice like Osmumten's fang."
      },
      differences: [
        "No rope needed: the tunnel always shows <i>Climb-down</i>.",
        "Kalphite soldiers and guardians in the lair poison you (one landed bite in four).",
        "Not in: the tattered head on the 256th kill, Konar keys, the legs that fall off in the molt, the hive-wall tunnel."
      ],
      osrs: "Kalphite Queen"
    },
    {
      id: "king_black_dragon", name: "King Black Dragon", group: "bosses", tracker: ["King Black Dragon"],
      pvp: "revenantCaves",
      summary: "The three-headed dragon in his lair: dragonfire and three special breaths.",
      intro: [
        "The King Black Dragon in a lair of your own. Bring an anti-dragon shield or antifire: he breathes from a distance."
      ],
      getThere: [
        "Go into the Revenant Caves (entrance {dir:revenant}). A copy of the King Black Dragon's lever hangs on a wall a few tiles from the cave's exit to the surface. <i>Pull</i> or <i>Private</i> takes your team to its lair, for free. The lever on the lair's south wall takes you back."
      ],
      team: [
        "Your team gets its own lair. He appears about 6 seconds after you arrive and comes straight at you.",
        "The player who did the most damage gets the drops. The next dragon appears {secs:16} after a kill for whoever is still in the lair.",
        "Kills count for the whole team."
      ],
      fights: [
        {
          id: "king_black_dragon", name: "King Black Dragon",
          text: ["Up close one attack in two is a breath, the rest bites. From a distance it is always a breath."],
          attacks: [
            { name: "Bite", text: "Melee. Protect from Melee." },
            { name: "Fire breath", text: "Half his breaths, up to 65 unprotected. A shield, antifire or Protect from Magic cuts it down." },
            { name: "Poison breath", text: "Up to 50, and one time in two that it hurts, it poisons you (starting at 8)." },
            { name: "Ice breath", text: "Up to 50, and one time in two that it hurts, it freezes you for 10 ticks." },
            { name: "Shock breath", text: "Up to 50, and one time in two that it hurts, every stat but Hitpoints drops by 2. It stacks." }
          ]
        }
      ],
      echo: {
        name: "King Black Dragon (Echo)", tracker: "King Black Dragon (echo)",
        text: "Built, as it was in Raging Echoes. The King Black Dragon drops the <b>Wilderness echo orb</b> (1 in 10, and always by your 10th kill if you have none); carry it and the lever asks which dragon you want to face. The Echo (840 hitpoints) has a lair of its own and never bites: it walks after you until it is within 8 tiles and breathes every 4 ticks, one of five breaths. <b>Dragonfire</b>: a slow fireball at the tile you stand on that bursts in an X (the King Black Dragon's fire: a shield and antifire stop it). <b>Shocking</b>: a cross of electricity on your tile that drains 7 from every stat each tick you stand in it (3 ticks). <b>Icy</b>: freezes you if you are still on the tile. <b>Toxic</b>: envenoms you on the tile and leaves five pools of venom up to 4 tiles away. <b>Corrupting</b>: pink fire that follows you and turns your prayers off. Keep moving off the tile it aims at. At half its hitpoints it becomes immune and calls four black dragons round the lair (melee up close, a long-range breath further off); its own fire and electricity burn them, so lure them into it. Once they are dead it can be hurt again and is enraged: it breathes every 3 ticks, the X of fire is 5x5, the electricity lasts 12 ticks and the venom erupts twice. Drag it to a corner to get away from its pools. It drops the <b>thunder khopesh</b> and the <b>thousand-dragon ward</b> (1 in 25 each, and both on your 50th kill if you have not had them) and also rolls the normal table. The khopesh's hits have a 1 in 5 chance to call a lightning bolt on the 3x3 round the target (up to half your max hit); its special hits twice for up to 150% and calls a bolt of up to 225%. The ward makes you immune to dragonfire (not drakes'), icy breath, poison and venom."
      },
      differences: [
        "Every lair is private and free (no 50,000 coin fee).",
        "The odds of a special breath's extra effect (1 in 2) are a guess: the wiki only says \"a chance\"."
      ],
      osrs: "King Black Dragon"
    },
    {
      id: "scurrius", name: "Scurrius", group: "bosses", tracker: ["Scurrius"],
      summary: "The rat king of the Varrock Sewers: three phases, falling bricks and rats.",
      intro: [
        "Scurrius in a lair of your own, with the private room's numbers (500 hitpoints)."
      ],
      getThere: [
        "Go into the Varrock Sewers (entrance {dir:varrock}) and east to the broken bars. <i>Climb-through</i> takes your team into its lair. The sewage water on the far side is the way out."
      ],
      team: [
        "Your team gets its own lair. He comes back {secs:30} after a kill.",
        "The player who did the most damage rolls his main table. Everyone else in the lair rolls the second table (the wiki's non-MVP table).",
        "The food piles round the room heal you to full, once every 10 minutes, outside combat."
      ],
      fights: [
        {
          id: "scurrius", name: "Scurrius",
          text: ["He attacks every 4 ticks, then every 3 in the last phase."],
          attacks: [
            { name: "Phase 1 (above 80%)", text: "He walks up and swipes with his tail (up to 13, Protect from Melee). Now and then he brings bricks down." },
            { name: "Phase 2 (80% to 30%)", text: "He walks to a food pile and eats ten bites, five of which heal him (5 for each player in the room). While eating he uses only magic (up to 8), ranged (up to 7), bricks and rats, and takes 10% less damage. He eats once per fight." },
            { name: "Phase 3 (below 30%)", text: "He roars, goes to the middle and stays there: magic, ranged, bricks (often two or three in a row) and rats." },
            { name: "Falling bricks", text: "Shadows mark your tile and 14-19 others. About 3 seconds later anyone on one takes 15-22. Prayer doesn't help: move." },
            { name: "Giant rats", text: "Six at a time. Any hit kills one; they bite for up to 4 (up to 1 through Protect from Melee). The bone mace, bow and staff attack every tick against them." }
          ]
        }
      ],
      differences: [
        "No public room, no Peek counts, no Combat Achievements.",
        "How much he heals when he eats, and every timing, are guesses from another server."
      ],
      osrs: "Scurrius"
    },
    {
      id: "giants", name: "Obor and Bryophyta", group: "bosses", icons: ["obor", "bryophyta"], tracker: ["Obor and Bryophyta"],
      summary: "The hill giant and moss giant bosses, behind their gates, with their key chests.",
      intro: [
        "Obor (the hill giant boss) and Bryophyta (the moss giant boss), each in a lair of your own. Kill the boss, then open the chest with a key for its loot."
      ],
      getThere: [
        "<b>Obor:</b> the gate in the Edgeville Dungeon (entrance {dir:edgeville}). It's locked until a <b>giant key</b> has opened it once; after that it opens without one. You arrive north of the fence: <i>Climb</i> the rocks into the pit.",
        "<b>Bryophyta:</b> the gate in the Varrock Sewers (entrance {dir:varrock}), opened the same way with a <b>mossy key</b>. It drops your team straight into her lair, and she attacks at once.",
        "Hill giants drop giant keys and moss giants drop mossy keys (both boosted by the league's drop relics). The bosses drop them too, 1 in 16.",
        "To leave: Obor's gate halves or Bryophyta's rock pile (<i>Quick-exit</i> skips the question)."
      ],
      team: [
        "One lair per team for each giant. Only players in Obor's pit are fought, and only they can hurt him.",
        "After a kill, the first click on the chest brings the boss back {secs:15} later. With a key it also spends the key and spills the chest's loot beside it: one key per kill.",
        "Giant bones always drop: bury them where they fall (150 Prayer XP)."
      ],
      fights: [
        {
          id: "obor", name: "Obor",
          attacks: [
            { name: "Punch", text: "Up close, up to 22. One punch in four knocks you back up to 5 tiles." },
            { name: "Boulder", text: "From range, up to 26. Protect from Missiles halves it." },
            { name: "Stamp", text: "Rocks fall along the line to you. Step off it." }
          ]
        },
        {
          id: "bryophyta", name: "Bryophyta",
          attacks: [
            { name: "Punch", text: "Up close, up to 16. One that hits in four poisons you (8)." },
            { name: "Earth blast", text: "Magic, up to 10, from anywhere within 8 tiles. She never moves." },
            { name: "Growthlings", text: "Once she's lost a quarter of her health, she may call three growthlings. She takes no damage while one lives. Only an axe or magic secateurs, equipped, can kill them (one per hit). The logs in her lair give you a bronze axe." }
          ]
        }
      ],

      differences: [
        "Bryophyta's staff never saves a nature rune (the main game saves 1 in 15).",
        "Her mossy key is 1 in 16 on a moss giant task too (the main game gives 1 in 8).",
        "No entry fade, no Combat Achievements."
      ],
      osrs: "Obor"
    },
    {
      id: "dagannoth_kings", name: "Dagannoth Kings", group: "bosses", icons: ["dagannoth_rex", "dagannoth_prime", "dagannoth_supreme"], tracker: ["Dagannoth Kings"],
      summary: "Rex, Prime and Supreme in their lair, each weak to a different style, with the spinolyps.",
      intro: [
        "The three Dagannoth Kings in a copy of their lair for your team. Each king is weak to one style and fights with another, so the usual way is to take them one at a time."
      ],
      getThere: [
        "Climb down the Kings' ladder, {dir:dk_ladder}, west of Vorkath's boat. <i>Standard</i> and <i>Slayer</i> both go to your team's lair (the kings count for a Dagannoth task either way). <i>Peek</i> says how many of your team are in. The ladder up beside where you land takes you out."
      ],
      team: [
        "Your team gets its own lair. A king that has a target keeps them anywhere in the lair until they leave or die.",
        "Each king comes back {secs:150} after it dies.",
        "Drops fall at the middle of the king, for whoever did the most damage."
      ],
      fights: [
        {
          id: "dagannoth_rex", name: "Dagannoth Rex",
          attacks: [{ name: "Melee (slash)", text: "Up to 26, every 4 ticks. Protect from Melee. Weak to magic: he has very high ranged Defence." }]
        },
        {
          id: "dagannoth_prime", name: "Dagannoth Prime",
          attacks: [{ name: "Magic", text: "Up to 50, every 4 ticks, and it also hits everyone within a tile of his target. Protect from Magic. Weak to ranged." }]
        },
        {
          id: "dagannoth_supreme", name: "Dagannoth Supreme",
          attacks: [{ name: "Ranged", text: "Up to 30, every 4 ticks, and it also hits everyone within 3 tiles of his target. Protect from Missiles. Weak to melee." }]
        },
        {
          id: "spinolyp", name: "Spinolyps",
          text: ["25 of them round the water's edge. They never move, and dive now and then."],
          attacks: [{ name: "Spine or magic", text: "Every 4 ticks at the nearest player within 10 tiles, up to 10. The magic hit drains a Prayer point; the spine can poison." }]
        }
      ],
      differences: [
        "Every lair is private; there is no separate Slayer-only lair.",
        "The Waterbirth Island Dungeon itself is not on the isle, only the kings' lair.",
        "Not in: the spectral shield halving the spinolyp drain."
      ],
      echo: {
        name: "Dagannoth Kings (Echo)", tracker: "Dagannoth Kings (echo)",
        text: "Built, as they were in Raging Echoes. Each king drops the <b>Fremennik echo orb</b> (1 in 10, and always by your 10th kill if you have none); carry it and the Kings' ladder asks which kings you want to face. The Echo kings have a lair of their own and share <b>one pool of 1,800 hitpoints</b>: a hit on any of them comes off all three, and they die together. Their max hits: Rex 26, Prime 50, Supreme 26. All three go for one player (whoever has done the most damage to them) on a <b>5-tick cycle</b>: Prime's magic on the first tick, Supreme's ranged on the second, Rex's melee on the third, then two quiet ticks. The prayer that counts is the one up on each king's attack tick, not when the hit lands: have Protect from Magic up on Prime's tick, Missiles on Supreme's, Melee on Rex's, then move or attack in the quiet ticks. Rex stands still for a few ticks when they first appear. Prime and Rex pray against every style, Supreme does not, so hit Supreme first. Once 250 damage has been dealt since the last change, the prayers move on at Prime's next tick: the open king prays again and the next one stops praying (Rex, then Prime, then Supreme again), with a rumble and a camera shake. The tick after, the spinolyps round the edge (some rising out of the water) spit poison: one glob always at your tile, the rest anywhere in the arena (12 to 28 the first time, 4 to 26 after). Shadows show where they will land, 4 ticks later, so step off. A pool of poison stays until the kings die, hurts 6-7 a tick and poisons you, so place the globs where you will not need to stand. At 350 hitpoints they enrage: no more prayers, and the spinolyps spit the tick after and then every cycle on Supreme's tick, so finish them fast with the style you hit hardest. Each king drops its normal table to whoever did the most damage to it (hit each king once to get all three drops), and whoever did the most damage to the three also gets a roll for the <b>amulet of the monarchs</b> and the <b>emperor ring</b> (1 in 25 each, and both on your 50th kill if you have not had them): plain stat items, the best neck and ring the league has. The three come back together 50 ticks after the kill."
      },
      osrs: "Dagannoth Kings"
    },
    {
      id: "wilderness", name: "Wilderness bosses", group: "bosses", icons: ["callisto", "venenatis", "vetion"], tracker: ["Wilderness bosses"],
      pvp: "wildernessBossLairs",
      summary: "Callisto, Venenatis and Vet'ion, and their smaller versions Artio, Spindel and Calvar'ion.",
      intro: [
        "The six Wilderness bosses, each in its real lair. These lairs are <b>shared</b>: every team fights the same boss, and the loot goes by damage dealt.",
        "Artio, Spindel and Calvar'ion are the weaker versions of Callisto, Venenatis and Vet'ion. Their kills count for the bigger boss's tasks."
      ],
      getThere: [
        "Go into the Revenant Caves (entrance {dir:revenant}). Each lair has its door in the caves (see the list below for where). <i>Enter</i> takes you to the lair; <i>Peek</i> says how many are inside. There is no fee.",
        "Leaving Callisto's, Venenatis's or Vet'ion's lair puts you in the Escape Caves, full of bears and spiders that chase you. Its exits all lead back to the Revenant Caves. The three smaller lairs open straight back into the Revenant Caves."
      ],
      team: [
        "Everyone in a lair is a target. A boss left alone for 50 ticks heals and walks home.",
        "The top ten damage dealers each roll the drop table, with ordinary drops scaled by their share of the damage. Each kill gives one unique roll, handed to one of the ten by share. Pets are rolled for each player at their share.",
        "A kill counts once per team, for the teammate who did the most damage. Each boss comes back {secs:11} after it dies (Vet'ion {secs:15})."
      ],
      fights: [
        {
          id: "callisto", name: "Callisto",
          text: ["1,000 hitpoints. He walks up to his target. Melee, then 6 ticks; ranged 5; the orb 8."],
          attacks: [
            { name: "Melee", text: "35-55, never misses, and hits everyone within a tile of the target. Protect from Melee takes off half." },
            { name: "Crescent (ranged)", text: "Up to 31 at everyone out of reach. Protect from Missiles stops it." },
            { name: "Wind orb", text: "Every 8-12 attacks. Without Protect from Magic you're thrown 3 tiles away: 5 damage, plus 15 for each tile a wall stopped you short." },
            { name: "Roars and traps", text: "At 66% and 33% he roars (breaking a freeze). From the first roar, five bear traps go down every 6 ticks: stepping on one holds you and hits up to 15." }
          ]
        },
        {
          id: "artio", name: "Artio",
          text: ["450 hitpoints. Callisto's fight with smaller numbers: melee 15-35, crescent up to 17."]
        },
        {
          id: "venenatis", name: "Venenatis",
          text: ["850 hitpoints. She never walks to a target: next to her you get the lunge, everyone else 8 ranged then 8 magic attacks. Every 4 attacks she moves."],
          attacks: [
            { name: "Lunge, ranged, magic", text: "Up to 21, 35 and 30." },
            { name: "Spiderlings", text: "Two on her first ranged attack, up to six. Each bites for up to 3 and drains a Prayer point. Each one alive raises her max hit by 10% and cuts your protection prayer by 20%: kill them." },
            { name: "Sticky web", text: "A 7x5 web for 12 ticks: 3 damage a tick, 3 Prayer and 10% run energy." }
          ]
        },
        {
          id: "spindel", name: "Spindel",
          text: ["515 hitpoints. Venenatis's fight with smaller numbers: up to 14, 31 and 24."]
        },
        {
          id: "vetion", name: "Vet'ion",
          text: ["255 hitpoints in each form. He walks up to his target and stands still while each attack lands."],
          attacks: [
            { name: "Lightning", text: "Glowing circles mark five tiles; a moment later the strike hits the 3x3 round each: up to 44 in the middle, half round it. Prayer doesn't help: move." },
            { name: "Shield bash", text: "Next to him, shadows mark two lines in front of you for 4 ticks; then the bash hits up to 35 and stuns for 8 ticks." },
            { name: "Hellhounds", text: "At half health he calls two skeleton hellhounds and can't be hurt while they live." },
            { name: "Second form", text: "When the first form falls he rises with full health, enraged: twelve strikes in a circle, harder hits, greater hellhounds. Five minutes without a kill and he goes back." }
          ]
        },
        {
          id: "calvarion", name: "Calvar'ion",
          text: ["150 hitpoints in each form. Vet'ion's fight with smaller numbers: lightning up to 26, bash up to 26."]
        }
      ],

      differences: [
        "No fee, no kill-count gate, no teleport lock, no Wilderness diary or Slayer requirements.",
        "The lair doors are in the Revenant Caves rather than on the Wilderness surface.",
        "The Escape Caves don't drain your prayer.",
        "How often some attacks come (the orb, the bash), trap and web lengths and stun lengths are guesses."
      ],
      osrs: "Callisto"
    },
    {
      id: "god_wars", name: "God Wars Dungeon", group: "bosses", icons: ["kreearra", "graardor", "zilyana", "kril"], tracker: ["God Wars Dungeon"],
      summary: "Kree'arra, General Graardor, Commander Zilyana and K'ril Tsutsaroth, with their bodyguards.",
      intro: [
        "The four generals of the God Wars Dungeon, each with three bodyguards, behind the doors of their strongholds. The followers in the dungeon attack you unless you wear an item of their god."
      ],
      getThere: [
        "The God Wars Dungeon entrance is {dir:godwars}. Climb down the rope into the dungeon.",
        "<b>Getting to the doors.</b> Saradomin's side needs 70 Agility (not boosted) to tie and climb the ropes. Armadyl's is across the pillar, Bandos's past the gong, and Zamorak's across the river (you swim; swimming north drains your prayer).",
        "<b>Kill count.</b> A door opens once you have killed 40 followers of that god. It's a one-off: entering doesn't spend them. Or use an <b>ecumenical key</b> instead (it is used up). Any follower drops one 1 in 60, and you can carry up to three.",
        "Each door has <i>Open (normal)</i> for the shared room, <i>Open (private)</i> for your team's own room, and <i>Peek</i>. The altar's <i>Teleport</i> takes you out."
      ],
      team: [
        "Private rooms are one per team. The general and bodyguards come back {secs:150} after they die, while anyone is inside.",
        "When a room empties, everyone in it heals to full and their stats reset.",
        "The <b>altars</b> restore your Prayer, plus one point over your maximum for each item of that god you wear, once every 10 minutes and not in combat."
      ],
      fights: [
        {
          id: "kreearra", name: "Kree'arra",
          text: ["Can't be hit with melee (nor her bodyguards and the Armadyl followers), except with a halberd or salamander. She attacks every 3 ticks."],
          attacks: [
            { name: "Tornadoes", text: "When someone is attacking her: ranged up to 69 (Protect from Missiles) or magic up to 21 (Protect from Magic) at everyone in the chamber, each pushed a tile away." },
            { name: "Melee", text: "When nobody attacks her she flies to her target and swipes, up to 26 (Protect from Melee)." },
            { name: "Bodyguards", text: "Flight Kilisa melee 15, Wingman Skree magic 16, Flockleader Geerin ranged 25, every 5 ticks." }
          ]
        },
        {
          id: "graardor", name: "General Graardor",
          text: ["Every 6 ticks, from next to his target."],
          attacks: [
            { name: "Punch", text: "Two attacks in three: crush up to 60. Protect from Melee." },
            { name: "Ground slam", text: "One in three: 15-35 to everyone in the chamber (ranged, Protect from Missiles)." },
            { name: "Sergeants", text: "Strongstack melee 15, Steelwill magic 15, Grimspike ranged 21. They switch to whoever last hurt Graardor." }
          ]
        },
        {
          id: "zilyana", name: "Commander Zilyana",
          text: ["Fast: an attack every 2 ticks, from next to her target."],
          attacks: [
            { name: "Melee", text: "Up to 27. Protect from Melee." },
            { name: "Magic", text: "10-20 when it lands. Protect from Magic." },
            { name: "Bodyguards", text: "Starlight melee 15, Growler magic 16, Bree ranged 16, every 5 ticks." }
          ]
        },
        {
          id: "kril", name: "K'ril Tsutsaroth",
          text: ["Every 6 ticks, from next to his target."],
          attacks: [
            { name: "Swipe", text: "Two in three: slash up to 46 (Protect from Melee). One that lands can poison you, even through the prayer." },
            { name: "Magic", text: "One in three: 10-30. Protect from Magic." },
            { name: "Prayer smash", text: "Against someone praying Protect from Melee, one swipe in nine: he shouts, always hits 35-49 through the prayer and drains half your Prayer points (a quarter with a spectral spirit shield)." },
            { name: "Bodyguards", text: "Tstanon Karlak melee 15, Zakl'n Gritch ranged 21, Balfrug Kreeyath magic 16. When K'ril dies they each go for a random player." }
          ]
        }
      ],
      differences: [
        "Nex and the Ancient Prison are not in.",
        "The generals and bodyguards ignore god items: they always attack.",
        "The crossings don't need their items (hammer, grapple, rope) for the event.",
        "Private rooms are free (no 150,000 coin fee), and Peek counts only the shared room."
      ],
      osrs: "God Wars Dungeon"
    },

    // ------------------------------------------------------------------ raids and minigames
    {
      id: "fight_caves", name: "Fight Caves", group: "raids", tracker: ["Fight Caves"],
      summary: "Waves of TzHaar monsters ending with TzTok-Jad, for the fire cape.",
      intro: [
        "The TzHaar Fight Cave, for your team. Clear the waves and kill TzTok-Jad for a fire cape each."
      ],
      getThere: [
        "The cave entrance is in Mor Ul Rek. Go into Karamja Dungeon (entrance {dir:karamja}) and through the cave at its east end into Mor Ul Rek. <i>Enter</i> the Fight Cave there.",
        "Teammates who enter while a run is going join it. A run ends when nobody is left inside (death, leaving, teleport or logout), and the next entry starts fresh. If you die you can walk back in and rejoin a run that's still going."
      ],
      team: [
        "Your team gets its own cave. Monsters go for the nearest player. No extra waves or health for a second player.",
        "Everyone <b>inside the cave</b> when Jad dies gets the rewards, and you're all sent out shortly after."
      ],
      fights: [
        {
          id: "jad", name: "TzTok-Jad",
          text: ["Jad attacks <b>every player in the cave</b> at once, each with their own roll."],
          attacks: [
            { name: "Magic and ranged", text: "Up to 97. Watch the animation and switch prayer: prayer is checked when the hit lands, so the right prayer blocks all of it." },
            { name: "Melee", text: "When you stand next to him." },
            { name: "Healers", text: "Below 150 hitpoints, once, Yt-HurKot healers appear and heal him 5 every 4 ticks while near him. They only fight if attacked." }
          ]
        }
      ],
      drops: [
        ["Fire cape", "Always"],
        ["Tokkul (8,032)", "Always"],
        ["TzRek-Jad", "1 in 200"]
      ],
      differences: [
        "The event chooses between the full 63 waves and a short version; players can't pick.",
        "Monster spawn points are moved so every monster can walk to you (the engine has no pathfinding).",
        "Tz-Kih drains 1 Prayer point a hit; Yt-MejKot heals itself or a monster below half health. The fire cape can't be traded in yet."
      ],
      osrs: "TzHaar Fight Cave"
    },
    {
      id: "inferno", name: "Inferno", group: "raids", tracker: ["Inferno"],
      summary: "The Inferno's waves, the pillars, triple Jad and TzKal-Zuk, for the infernal cape.",
      intro: [
        "The Inferno, for your team: waves of TzHaar monsters, the three pillars, the Jad waves and TzKal-Zuk behind the Ancestral Glyph."
      ],
      getThere: [
        "In the inner city of Mor Ul Rek, through Karamja Dungeon (entrance {dir:karamja}) and the cave at its east end.",
        "The hot vent doors into the inner city let you through while you carry or wear a fire cape, or once you have given one up. An infernal cape alone doesn't open them.",
        "TzHaar-Ket-Keh, by the pit, takes one fire cape, once (Talk-to). From then on you can jump into the pit for the Inferno."
      ],
      team: [
        "Your team gets its own arena. Monsters go for the nearest player; Jad and Zuk hit everyone.",
        "Everyone inside when Zuk dies gets the rewards. A run counts once per team for the \"Complete N times\" tasks."
      ],
      fights: [
        {
          id: "zuk", name: "TzKal-Zuk",
          text: ["The last wave puts you on the north edge of the arena with Zuk in the wall and the Ancestral Glyph moving along the lava in front of you."],
          attacks: [
            { name: "Zuk's shot", text: "Every 10 ticks (7 when enraged) at every player, up to 148. No prayer stops it: stand behind the glyph." },
            { name: "The glyph", text: "600 hitpoints. While it stands, it covers anyone close behind it. Once it breaks, nothing does." },
            { name: "Sets", text: "A Jal-Xil and a Jal-Zek arrive behind you every 3.5 minutes and attack the glyph until a player hits them. Draw them off." },
            { name: "Jad", text: "At 480 hitpoints Zuk's own JalTok-Jad arrives, with three healers." },
            { name: "Enrage", text: "Below 240 Zuk attacks faster and four Jal-MejJak appear: they heal him, and once hit they throw lava instead." }
          ]
        }
      ],
      drops: [
        ["Infernal cape", "Always"],
        ["Tokkul (16,440)", "Always"],
        ["Jal-Nib-Rek", "1 in 100"]
      ],
      differences: [
        "The event chooses between the full 69 waves and a short version.",
        "No rock outcrops (blind spots) on Zuk's platform: they aren't in the map data.",
        "Zuk's damage can be tick-eaten. Healers you've hit don't go back to healing."
      ],
      osrs: "The Inferno"
    },
    {
      id: "toa", name: "Tombs of Amascut", group: "raids", icons: ["toa", "toa_expert"], tracker: ["Tombs of Amascut"],
      summary: "The full raid for your party: four paths, the Wardens, invocations and loot points.",
      intro: [
        "The Tombs of Amascut in a copy of its own for your party: all four paths (Het, Apmeken, Crondis, Scabaras) with their bosses, the Wardens, the invocations and raid level, supplies and the vault."
      ],
      getThere: [
        "The secret entrance is a hole in the sand of the south-east beach, just west of the agility arena hut. Climb down to reach the raid lobby; its exit brings you back.",
        "Form a party at the obelisk (up to 8 players, not only your league team), set the invocations, and go in together."
      ],
      team: [
        "A raid must clear <b>{toaPaths}</b> of the 4 paths before the Wardens open.",
        "Loot points are per player: everyone starts on 5,000, can hold up to 64,000, and loses 20% of their own points on a death.",
        "A failed raid keeps your items. Everything the raid gave you is taken away when you leave."
      ],
      fights: [
        {
          id: "toa", name: "The raid",
          attacks: [
            { name: "Path of Het", text: "The beam puzzle, then Akkha and his shadows." },
            { name: "Path of Apmeken", text: "Eight baboon waves with Apmeken's Sight, then Ba-Ba with her boulders and rockfalls." },
            { name: "Path of Crondis", text: "Water the palm past crocodiles and traps, then Zebak with his waves, jugs and blood clouds." },
            { name: "Path of Scabaras", text: "The four puzzle chambers, then Kephri with her eggs, swarms and overlords." },
            { name: "The Wardens", text: "The obelisk, then the charged Warden and its core, then the final room's floor slams, siphons and phantoms." }
          ]
        }
      ],
      drops: [
        ["Tumeken's guardian", "Varies"],
        ["Tumeken's shadow (uncharged)", "Varies"],
        ["Elidinis' ward", "Varies"],
        ["Masori mask", "Varies"],
        ["Masori body", "Varies"],
        ["Masori chaps", "Varies"],
        ["Lightbearer", "Varies"],
        ["Osmumten's fang", "Varies"],
        ["Thread of elidinis", "Varies"],
        ["Breach of the scarab", "Varies"],
        ["Eye of the corruptor", "Varies"],
        ["Jewel of the sun", "Varies"],
        ["Jewel of amascut", "Varies"],
        ["Menaphite ornament kit", "Varies"],
        ["Cursed phalanx", "Varies"],
        ["Masori crafting kit", "Varies"],
        ["Cache of runes", "Varies"]
      ],
      differences: [
        "Raids below level 150 (Entry mode) don't count for the completion tasks, as in the main game.",
        "Team uniques are an isle rule (the Raging Echoes league gave them from level 500).",
        "Some numbers are guesses (see the build notes). Still being polished after playtests."
      ],
      osrs: "Tombs of Amascut"
    },
    {
      id: "tob", name: "Theatre of Blood", group: "raids", tracker: ["Theatre of Blood"],
      summary: "Normal mode for parties of up to {tobCap}: the six fights, the supply chests and the vault.",
      intro: [
        "The Theatre of Blood (Normal mode) in a copy of its own for your party: the Maiden of Sugadinti, the Pestilent Bloat, the Nylocas, Sotetseg, Xarpus and Verzik Vitur, then the vault. Every run is all six rooms."
      ],
      getThere: [
        "The Mysterious Stranger, {dir:tob_stranger}, takes you to the real Ver Sinhaza, with its bank. The stranger outside the theatre brings you back.",
        "Make or join a party at the notice board (up to <b>{tobCap}</b> players, not only your league team), then go in through the theatre's entrance together."
      ],
      team: [
        "Bosses scale with the party as in the main game up to 5. Past 5 they get 12.5% more hitpoints a player.",
        "The board and the health bars show the first five players; players six to eight are listed in chat.",
        "A player who dies waits in the room's jail until the room is cleared. If everyone dies, the party is put outside. Your items are kept (the isle's rule), so the retrieval chest is always empty.",
        "There are supply chests after the Bloat and after Sotetseg, paid for with points earned from damage."
      ],
      fights: [
        {
          id: "tob", name: "The six rooms",
          attacks: [
            { name: "The Maiden of Sugadinti", text: "Blood throws and splats, and Matomenos that walk to her and heal her if they reach her." },
            { name: "The Pestilent Bloat", text: "Walks its loop dropping flies and hands from the ceiling. Hit it while it sleeps." },
            { name: "The Nylocas", text: "Waves crawl out of the tunnels at the pillars; kill each colour with the matching style. Then Nylocas Vasilias, who changes style." },
            { name: "Sotetseg", text: "Red and blue balls, the big ball shared by the party, and the maze: one player runs it in the Shadow Realm while the rest follow the glowing path." },
            { name: "Xarpus", text: "Exhumed pools to heal it first, then spit and poison pools, then the stare: don't hit it in the quadrant it faces." },
            { name: "Verzik Vitur", text: "Talk to her to start. Phase 1 behind the pillars (use the Dawnbringer), phase 2's flight, bounces and Nylocas, phase 3's webs, yellows, tornadoes and green ball." }
          ]
        }
      ],
      drops: [
        ["Lil' Zik", "Varies"],
        ["Scythe of vitur (uncharged)", "Varies"],
        ["Ghrazi rapier", "Varies"],
        ["Sanguinesti staff (uncharged)", "Varies"],
        ["Justiciar faceguard", "Varies"],
        ["Justiciar chestguard", "Varies"],
        ["Justiciar legguards", "Varies"],
        ["Avernic defender hilt", "Varies"],
        ["Vial of blood", "Varies"],
        ["Sanguine dust", "Varies"],
        ["Holy ornament kit", "Varies"],
        ["Sanguine ornament kit", "Varies"]
      ],
      differences: [
        "Normal mode only. Parties of up to {tobCap} (the main game stops at 5).",
        "The ornament kits are rolled in the vault at Hard Mode rates, so their tasks can be done.",
        "The scythe and staff are charged straight from the inventory, not through the Vyre well.",
        "Logging out or teleporting leaves the raid. No spectating, scoreboard or MVP.",
        "Some numbers are guesses (see the build notes). Still being polished after playtests."
      ],
      osrs: "Theatre of Blood"
    },
    {
      id: "cox", name: "Chambers of Xeric", group: "raids", icons: ["cox", "cox_cm"], tracker: ["Chambers of Xeric"],
      summary: "Normal and Challenge Mode, random layouts, the full prep and the Great Olm.",
      intro: [
        "The Chambers of Xeric on the real Mount Quidamortem, in a copy of its own for your party. Normal raids get a random layout from the main game's patterns: two floors of combat rooms, puzzles, scavengers and resource rooms, then the Great Olm. Challenge Mode is the fixed three-floor layout with every room."
      ],
      getThere: [
        "The Mountain Guide at the little camp by the flax field, {dir:cox_guide}, takes you to the guides' camp on Mount Quidamortem (Talk-to or Travel); the guide there brings you back. Xeric's talisman's <i>Xeric's Honour</i> lands there too, once you've read the ancient tablet from the raid.",
        "The way down the mountain is fenced off for the event.",
        "Make a party at the recruiting board (up to <b>{coxCap}</b> players, not only your league team) and go in through the entrance. The leader starts the raid from the side panel."
      ],
      team: [
        "Monsters scale with the party's size and levels, as in the main game, for any size up to the cap.",
        "Gather and make your own supplies inside: fish and bats, herbs, the raid's potions (overloads, Xeric's aid, revitalisation, prayer enhance), kindling, and storage units built from mallignum planks.",
        "Points come from damage, cooking, potions, storage units, shortcuts and thieving. A death costs 40% of your points. Your items are kept (the isle's rule).",
        "A player who dies wakes at the start of the floor they reached."
      ],
      fights: [
        {
          id: "olm", name: "The Great Olm",
          text: ["At least four phases (one more for every 8 players). Kill both claws each phase, then the head on the last."],
          attacks: [
            { name: "Phase specials", text: "Crystal bursts, lightning and teleport swaps, in the main game's order." },
            { name: "Head attacks", text: "Ranged and magic, with a 20% chance to switch style after each attack. Spheres take half your hitpoints unless prayed against." },
            { name: "Acid, fire and crystals", text: "Acid spray and drip, deep burn, the fire wall, falling crystals and crystal bombs." },
            { name: "Left claw", text: "Heals, shocks, stuns or brings the roof down." }
          ]
        }
      ],
      drops: [
        ["Olmlet", "Varies"],
        ["Twisted bow", "Varies"],
        ["Elder maul", "Varies"],
        ["Kodai insignia", "Varies"],
        ["Dragon claws", "Varies"],
        ["Ancestral hat", "Varies"],
        ["Ancestral robe top", "Varies"],
        ["Ancestral robe bottom", "Varies"],
        ["Dinh's bulwark", "Varies"],
        ["Dexterous prayer scroll", "Varies"],
        ["Arcane prayer scroll", "Varies"],
        ["Dragon hunter crossbow", "Varies"],
        ["Twisted buckler", "Varies"],
        ["Torn prayer scroll", "Varies"],
        ["Dark relic", "Varies"],
        ["Onyx", "Varies"],
        ["Twisted ancestral colour kit", "1 in 75 (Challenge Mode)"],
        ["Metamorphic dust", "1 in 400 (Challenge Mode)"]
      ],
      differences: [
        "Parties are made on the board only (there is no friends chat), so the channel's rank rules are left out.",
        "Logging out leaves the raid. Some rooms open their way on when done instead of with an exit crystal.",
        "The crab puzzle is simplified. Xeric's talisman only does Xeric's Honour. The Kodai wand's rune saving isn't built.",
        "Some numbers are guesses (see the build notes). Still being polished after playtests."
      ],
      osrs: "Chambers of Xeric"
    },
    {
      id: "gauntlet", name: "The Gauntlet", group: "raids", icons: ["gauntlet", "corrupted_gauntlet"], tracker: ["The Gauntlet"],
      pvp: "soulWarsArena",
      summary: "Normal and Corrupted, as a duo: gather, craft crystal gear, then fight the Hunllef.",
      intro: [
        "The Gauntlet and the Corrupted Gauntlet, for your team in one shared maze. Gather resources, craft crystal weapons and armour and cook food, then fight the Hunllef together."
      ],
      getThere: [
        "The portal stands in the Soul Wars arena, west of the Tombs of Amascut door. Reach the arena through the blue or red portal in the lobby's waiting areas. The portal takes you to the Gauntlet lobby; the platform there brings you back.",
        "Talk to Bryn first. You go in with an <b>empty pack and nothing worn</b>: the run hands out a starting kit and takes it back on the way out. Corrupted opens after one normal completion.",
        "A crystal singing bowl beside the portal on the isle turns the seeds from the chest into crystal armour, tools and weapons."
      ],
      team: [
        "Both teammates enter together into one maze and fight one Hunllef. Nodes are shared, packs are not. A teammate can still join while you're preparing.",
        "The Hunllef switches target every attack between the players still alive.",
        "A player who dies is out of the run (they lose the kit and get the \"anything else\" reward). The run ends when both are out or the Hunllef dies.",
        "Points, rewards and stats are per player. Completions count once per team for team tasks."
      ],
      fights: [
        {
          id: "hunllef", name: "The Hunllef",
          text: ["600 hitpoints (Corrupted: 1,000). Its attack style changes every four attacks, and it protects against one style at a time."],
          attacks: [
            { name: "Ranged and magic", text: "It changes style every four attacks (across both players). Your protection prayer and armour tier decide how hard it hits you." },
            { name: "Its prayer", text: "It switches protection after every sixth hit you land that isn't of the style it's protecting." },
            { name: "Stomp", text: "Standing under it." },
            { name: "Tornadoes and floor", text: "Tornadoes chase you for 20 ticks; floor tiles light up and then hurt. Both get worse as its health falls." }
          ]
        }
      ],
      drops: [
        ["Crystal shards", "Always"],
        ["Youngllef", "Varies"],
        ["Crystal armour seed", "Varies"],
        ["Crystal weapon seed", "Varies"],
        ["Enhanced crystal weapon seed", "Varies"],
        ["Elite clue scroll", "Varies"],
        ["Gauntlet cape", "First Corrupted kill"]
      ],
      echo: { name: "Corrupted Hunllef (Echo)", tracker: "Corrupted Hunllef (echo)", text: "Built, as it was in Raging Echoes, its fight following recordings of the real thing. Beating the Corrupted Hunllef always puts a <b>Tirannwn echo orb</b> in the chest if you have none. Carry it to either Gauntlet entrance and you are asked <i>Fight the Echo of the Hunllef?</i>; your teammate joins the same run. There is no gathering: you start beside the Hunllef's room wearing perfected corrupted armour and the halberd, with the bow, the staff, a perfected crystal dagger, 14 paddlefish and two Egniol potions in your pack. The Echo has 1,100 hitpoints. 5 ticks after you arrive it prays against all three styles at once, and it keeps that prayer until the dagger's special breaks it; the style of your next attack after the special is the one it then prays against. At 75%, 50% and 25% it prays against all three again at your next attack, broken or not, and waits 6 ticks before attacking. It attacks every 4 ticks (5 after its 4th attack of a style), and each attack hits twice at once: up to 35 a hit, or up to 7 with the right prayer, and with the prayer most hits miss. The last ranged attack before it switches to magic is usually a striped orb: turn your overhead prayer off before it lands, or take 19-33 and lose your prayers and 25-30 Prayer. The first magic attack after a plain ranged run is usually the prayer-disabling shot (never after the orb). Every 9 to 14 attacks it summons 2-4 of its own tornadoes, which chase you for 20 ticks. Route tornadoes walk round the edge of the room and across its diagonals: one from the start, one more at each of those marks; one catching you hits 17-26 and turns your prayers off. The floor turns crimson then orange in set patterns, one after another, faster as it weakens. Tornadoes and orange tiles hurt you if you were still on them at the end of the last tick. The chest gives the normal Corrupted loot plus the <b>crystal blessing</b> (1 in 15, and always on your 30th kill if you have not had one). Worn in the ammo slot, the blessing gives your melee attacks the crystal armour bonus the crystal bow gets." },
      differences: [
        "A duo run in one maze (the main game is solo).",
        "Resource nodes {nodes} for the event.",
        "No Song of the Elves check. Only a small set of crystal singing recipes (no charging or degrading)."
      ],
      osrs: "The Gauntlet"
    },
    {
      id: "colosseum", name: "Fortis Colosseum", group: "raids", tracker: ["Fortis Colosseum"],
      summary: "Twelve waves with modifiers, then Sol Heredit, as a duo.",
      intro: [
        "The Fortis Colosseum for your team: twelve waves from the wiki with all 14 modifiers, ending with Sol Heredit. Loot builds up in a chest each wave."
      ],
      getThere: [
        "Minimus, {dir:colosseum_minimus}, takes you to the real lobby under the Colosseum; its stairs bring you back. The ring of dueling's <i>Fortis Colosseum</i> goes there too.",
        "Speak to Minimus once to open the tunnel. The tunnel puts your team in its own copy of the arena."
      ],
      team: [
        "Before each wave, the first player to confirm the intermission screen picks the team's modifier.",
        "Each monster goes for the nearest player. Damage, Doom, Blasphemy and the \"no damage\" Glory are per player.",
        "A player who dies wakes in the lobby with their chest frozen, and walks back in at the next intermission. If everyone fighting dies, the run is lost.",
        "Between waves, leaving is a forfeit: your chest comes out for you and your partner can carry on. Teleporting or logging out loses the loot."
      ],
      fights: [
        {
          id: "sol", name: "Sol Heredit",
          text: ["Wave 12. He greets each player who hasn't beaten him, jumps down, and the barricade goes up."],
          attacks: [
            { name: "Spear and shield", text: "His spear and shield patterns, as in the main game." },
            { name: "Triple attack", text: "Three hits in a row; pray early." },
            { name: "Grapple", text: "He calls a gear slot: click it. On the last tick it is a perfect parry." },
            { name: "Phases", text: "Sand and crystals fill the arena as he weakens, then he enrages." }
          ]
        }
      ],
      drops: [
        ["Dizana's quiver (uncharged)", "Always"],
        ["Smol Heredit", "1 in 200"],
        ["Sunfire fanatic helm", "Varies"],
        ["Sunfire fanatic cuirass", "Varies"],
        ["Sunfire fanatic chausses", "Varies"],
        ["Echo crystal", "Varies"],
        ["Tonalztics of ralos (uncharged)", "Varies"],
        ["Sunfire splinters", "Varies"],
        ["Uncut onyx", "Varies"]
      ],
      echo: {
        name: "Sol Heredit (Echo)", tracker: "Sol Heredit (echo)",
        text: "Built, as he was in Raging Echoes. Beating Sol Heredit puts a <b>Varlamore echo orb</b> in the chest; carry it through the tunnel and you can choose the Echo instead of the Colosseum. That run is his wave alone, with no modifiers and no Glory. He has 1,725 hitpoints and wears the Echo's own lavender and magenta armour from the game files. Molten sand falls from the start, four healing totems (one hit each) come at every phase change and heal him 17 each until killed, and the light crystals walk along their edges to line up with you. His chest has wave 12's loot plus the <b>Sunlight spear</b> (1 in 5, always on your 10th kill if you have not had it) and the <b>Sunlit bracers</b> (1 in 7, always on your 14th)."
      },
      differences: [
        "A duo run (the main game is solo); the duo rules above are the isle's own.",
        "No Glory gate on the bank chest or the ring of dueling for the event.",
        "Some numbers are guesses and may need tuning."
      ],
      osrs: "Fortis Colosseum"
    },
    {
      id: "barrows", name: "Barrows", group: "raids", tracker: ["Barrows"],
      summary: "The six Barrows brothers in their crypts, the tunnels below and the chest at the middle.",
      intro: [
        "The real Barrows hill, with all six brothers, their crypts, the tunnels and the chest. Each player has a run of their own: which brothers you have killed, which one hides the tunnel and the doors' layout are yours alone, and they survive logging out."
      ],
      getThere: [
        "<i>Board</i> the <b>Swamp Boaty</b> or talk to Cyreg Paddlehorn beside it, {dir:barrows_boat}. Either takes you straight to the hill, just inside its north gate. The <b>Barrows Teleport</b> spell lands on the same spot.",
        "The hill is walled in: talk to Cyreg on the hill to go back to the isle, or teleport out (free). A spade lies by where you arrive and comes back after it is taken."
      ],
      team: [
        "The hill is shared by everyone, but each run is your own: a brother you wake fights you, and the creatures in the tunnels are yours.",
        "Prayer drains every 30 ticks in the crypts and tunnels (8, plus 1 for each brother you have killed).",
        "Dying or teleporting out ends what is up: the brothers and creatures go away. A looted run starts again with your next dig."
      ],
      fights: [
        {
          id: "barrows", name: "The brothers",
          text: [
            "<i>Dig</i> with a spade on a brother's mound to drop into his crypt, and <i>Search</i> his sarcophagus to wake him (\"You dare disturb my rest!\"). His first attack comes 3 ticks after he rises. The stairs take you back up.",
            "One brother's sarcophagus hides the tunnel instead (\"You've found a hidden tunnel, do you want to enter?\"). He doesn't rise there: he rises at the chest when you open it.",
            "A brother gives up if you get more than 8 tiles from where he rose (\"We'll finish this later...\") or go into the tunnels while he is up."
          ],
          attacks: [
            { name: "Ahrim the Blighted", text: "Magic, up to 20, from a distance. A quarter of his hits also lower your Strength by 5." },
            { name: "Dharok the Wretched", text: "Melee, up to 29, and up to twice that as his hitpoints fall. Kill him fast or from a distance." },
            { name: "Guthan the Infested", text: "Melee, up to 24. A quarter of his hits heal him by the damage." },
            { name: "Karil the Tainted", text: "Ranged, up to 20, from a distance. A quarter of his hits lower your Agility by 20%." },
            { name: "Torag the Corrupted", text: "Melee, up to 23. A quarter of his hits take 20% of your run energy." },
            { name: "Verac the Defiled", text: "Melee, up to 23. A quarter of his hits ignore your prayer and always land." }
          ]
        },
        {
          id: "tunnels", name: "The tunnels",
          text: [
            "Nine rooms joined by doors, with the chest in the middle room. Every door you go through raises something beside you: a skeleton, a bloodworm, a crypt rat, or (12 times in 128) a brother you have not killed yet.",
            "One of the four doors into the middle room is held by a puzzle: pick the shape that finishes the pattern (\"You hear the doors' locking mechanism grind open.\"). A wrong answer shifts the doors around (\"Wrong! The passages shift around you.\").",
            "The ladders in the corner rooms climb up to the tunnel brother's crypt."
          ]
        }
      ],
      drops: [
        ["Ahrim's hood", "Varies"],
        ["Ahrim's robetop", "Varies"],
        ["Ahrim's robeskirt", "Varies"],
        ["Ahrim's staff", "Varies"],
        ["Dharok's helm", "Varies"],
        ["Dharok's platebody", "Varies"],
        ["Dharok's platelegs", "Varies"],
        ["Dharok's greataxe", "Varies"],
        ["Guthan's helm", "Varies"],
        ["Guthan's platebody", "Varies"],
        ["Guthan's chainskirt", "Varies"],
        ["Guthan's warspear", "Varies"],
        ["Karil's coif", "Varies"],
        ["Karil's leathertop", "Varies"],
        ["Karil's leatherskirt", "Varies"],
        ["Karil's crossbow", "Varies"],
        ["Torag's helm", "Varies"],
        ["Torag's platebody", "Varies"],
        ["Torag's platelegs", "Varies"],
        ["Torag's hammers", "Varies"],
        ["Verac's helm", "Varies"],
        ["Verac's brassard", "Varies"],
        ["Verac's plateskirt", "Varies"],
        ["Verac's flail", "Varies"]
      ],
      differences: [
        "Barrows gear does not degrade in this league. Cyreg on the hill can still repair it (<i>Repair my Barrows equipment</i>).",
        "The relic drop boost does not apply to the chest.",
        "All four exit ladders show at once, the brothers get no hint arrow, and Dharok's damage and the creatures' stats are approximate.",
        "No ghommal's hilt or brothers' faces, and no Combat Achievements."
      ],
      osrs: "Barrows"
    },

    // ------------------------------------------------------------------ planned
    {
      id: "cerberus", name: "Cerberus", group: "bosses", tracker: ["Cerberus"],
      summary: "The three-headed hellhound below the Taverley Dungeon: three styles, her souls and lava.",
      intro: [
        "The full Cerberus fight in a lair of your own. She uses all three styles, and below two thirds and one third of her hitpoints her souls and her lava join in."
      ],
      getThere: [
        "Go down the Taverley Dungeon entrance, {dir:taverley}, and make your way to the hellhound area. <i>Crawl</i> into the cave on its east wall to reach the Key Master.",
        "<i>Turn</i> any of his three iron winches to enter your team's lair. You need <b>91 Slayer</b> (boosts count) but no Slayer task. <i>Peek</i> at a winch, or <i>Listen</i> to the Key Master, to hear how many of your team are inside.",
        "The portcullis behind you in the passage leads back to the Key Master. A <b>Key master teleport</b> (one of her drops) takes you straight to him."
      ],
      team: [
        "Your team gets its own lair. All three winches lead to it.",
        "She sits in the middle of her chamber until someone walks in, then stands up and a wall of flames rises across the passage behind you. Walking through the flames burns you for 5.",
        "If nobody is in the chamber for a few seconds she sits down again with all her hitpoints.",
        "Drops fall at her middle, and she sits down again {secs:15} after a kill."
      ],
      fights: [
        {
          id: "cerberus", name: "Cerberus",
          text: ["An attack every 6 ticks from up to 10 tiles away. Her pattern is fixed, so you can count it: the triple attack first and every 10th attack after; the souls every 7th attack under 400 hitpoints; lava every 5th under 200. When two would come together the triple comes first, then the souls. A soul or lava turn is a normal attack 1 time in 10."],
          attacks: [
            { name: "Bite, ranged and magic", text: "Up to 23 each. She only bites when you are next to her. Pray Protect from Magic or Missiles." },
            { name: "Triple attack", text: "Magic, ranged 2 ticks later, then a bite 2 ticks after that, which reaches you from any distance. Switch prayers in time." },
            { name: "Summoned Souls", text: "She howls, and three souls (red is melee, green is ranged, blue is magic) rise behind her. They attack you one at a time, west to east, 2 ticks apart. With the right prayer each drains 30 Prayer (15 with a spectral spirit shield). Without it each hits for 30 (22 with an elysian spirit shield), and eating won't save you." },
            { name: "Lava", text: "She growls and spits three pools: one where you stand, two at random. A pool hits for 10 as it lands and 15 every second tick while you stand in it. An anti-dragon shield or antifire potion lowers the burn to 12, a super antifire to 11. Step off." }
          ]
        }
      ],

      echo: { name: "Cerberus (Echo)", tracker: "Cerberus (echo)", text: "Built, as she was in Raging Echoes. Cerberus drops the <b>Asgarnia echo orb</b> (1 in 10, and always by your 10th kill if you have none); carry it and a winch asks which Cerberus you want to face. The Echo has a lair of her own and 1,620 hitpoints. She attacks in blocks of eight, one style each (magic, then ranged, then melee); her 4th and 8th attacks are two lava lines that spread towards where you stood and stay for the rest of the fight. After each block, and once below half hitpoints, three rows of souls attack front row first: pray against each or take 30 (they drain no Prayer). She drops <b>the dogsword</b> (1 in 25, and always on your 50th kill if you have not had one) and also rolls Cerberus' table." },
      differences: [
        "No Slayer task is needed, as in Raging Echoes. All three winches lead to the same lair.",
        "Ward of Arceuus is not in the league, so only the spectral spirit shield lowers the souls' drain."
      ],
      osrs: "Cerberus"
    },
    {
      id: "grotesque_guardians", name: "Grotesque Guardians", group: "bosses", tracker: ["Grotesque Guardians"],
      summary: "Dusk and Dawn on the roof of the Slayer Tower: four phases, a rock hammer to finish them.",
      intro: [
        "The full Grotesque Guardians fight on a roof of your own. You need 75 Slayer, a brittle key once, and a rock hammer (or a granite hammer) to finish each of them. Bring melee for Dusk and ranged or magic for Dawn."
      ],
      getThere: [
        "Go down into the Slayer Tower Basement (entrance {dir:slayer}) and talk to <b>Raulyn</b>, the ghost in the middle of it. He takes you up into the Slayer Tower, just inside its front doors. The tower is not part of the isle: its doors stay shut, and the ladder down beside the entrance is the way back to the basement and the isle.",
        "Climb to the top floor: the staircases, or the spiked chains (61 Agility up to the first floor, 71 to the top). The tower's monsters are all there (crawling hands, banshees, infernal mages, bloodvelds, aberrant spectres, gargoyles, nechryael, abyssal demons).",
        "The roof entrance on the top floor is locked until you use a <b>brittle key</b> on it, once. Gargoyles drop the key (1 in 150, no Slayer task needed) until you have unlocked the roof. With 75 Slayer (boosts count), <i>Go-through</i> takes your team to the roof. The Roof Exit on its south side takes you back to the top floor."
      ],
      team: [
        "Your team gets its own roof. Ring the <b>Cloister Bell</b> on its north side to wake the Guardians (a short cutscene; after 5 kills the bell also has <i>Quick-start</i>). No Slayer task is needed.",
        "The player who did the most damage to Dusk gets the drops. Ring the bell again for the next pair.",
        "Kills count for the whole team."
      ],
      fights: [
        {
          id: "grotesque_guardians", name: "Dusk and Dawn",
          text: [
            "<b>Phase 1</b>: Dusk hides behind his wing and nothing hurts him; attack Dawn with ranged or magic (melee cannot reach her). At 55% she flies off (she never drops below half).",
            "<b>Phase 2</b>: Dusk fights in the open and only melee hurts him. Do not stand under him. Rocks fall from above where their shadows show.",
            "<b>Lightning</b>: at 55% Dusk flies west and Dawn comes back east. Circles of lightning come down for a few seconds, one under each of you: stay out of them. Neither can be hurt.",
            "<b>Phase 3</b>: Dusk behind his wing again; Dawn as in phase 1, plus energy spheres that heal her 90 each unless you absorb them first. Below 10 hitpoints, finish her with the rock hammer.",
            "<b>Phase 4</b>: Dusk takes her essence and grows. He mixes melee and Dawn's stones, tramples whoever stands under him, and drags players into a prison of flames: get out (or onto the missing flame) within 5 ticks. Finish him with the rock hammer below 10 hitpoints."
          ],
          attacks: [
            { name: "Dusk's swipe", text: "Up to 15 (26 in phase 4). Protect from Melee only takes 80% off." },
            { name: "Dawn's stones", text: "Two stones of up to 9. Protect from Missiles." },
            { name: "Dawn's kick", text: "Up to 15 when you stand next to her. Protect from Melee." },
            { name: "Stone ball", text: "Lands round you: anyone within a tile is encased (stunned) and hit for up to 15." },
            { name: "Trample", text: "30-40 if you stand under Dusk in phases 2 and 4." },
            { name: "Blast", text: "Dusk glows, then blasts everyone next to him for 25-33, knocks them back and stuns them. Step away when he glows." },
            { name: "Rockfall", text: "Up to 22 and a stun within a tile of where a rock lands." },
            { name: "Lightning", text: "5-10 every tick within a tile of a circle." },
            { name: "Dusk's stones (phase 4)", text: "The first hits for 15 if it lands, the second for less; Protect from Missiles halves them." },
            { name: "Prison of flames", text: "Up to 65 if you are still in the cell after 5 ticks, and it heals Dusk. He cannot be hurt during the first one." }
          ]
        }
      ],
      echo: {
        name: "Grotesque Guardians (Echo)", tracker: "Grotesque Guardians (echo)",
        text: "Built, as it was in Raging Echoes, its fight following recordings of the real thing. The Guardians drop the <b>Morytania echo orb</b> (1 in 10, and always by your 10th kill if you have none); carry it and the roof entrance asks which you want to face. The Echo has a roof of its own, and <b>Dusk (Echo)</b> (1,080 hitpoints) is already waiting north of its middle as you arrive; the bell does nothing. He never walks. Every style hurts him and no rock hammer is needed. He attacks 6 ticks after you arrive and every 6 after that. Beside one of his sides he breathes a cone of flames over you (a row of 3, then 5; a fan off a corner): if you are still on it a tick later it hits 25-32, and no prayer helps. Anywhere else he fires two orbs of 21 (10 each through Protect from Missiles). Standing under him gets you trampled. Below 90% <b>Dawn (Echo)</b> (450 hitpoints, no melee) flies in from the east and can be hurt 8 ticks later: every 12 ticks, three stone blasts, one on your tile and two near it; a blast traps you only if you were on its tile the tick before it lands and still are (up to 12, 1 if you pray Missiles, and frozen 4 ticks). Below 65% <b>Definitely Not Dusk</b> (450 hitpoints) jumps in from the west the same way: every 12 ticks, 9-11 rocks across the roof, three near you; one landing where you stood hits 10-17 and knocks you out for 12 ticks. You can kill them or ignore them: killing Dusk ends the fight, and the other two fall with him. Below a third Dusk leaps south and flings you against the bell; from then on each attack also sends a line of fire towards you: still on it a tick later, you take two hits of 15-20, and the fire it leaves blocks the way for 15 ticks. The other two attack every 6 ticks. The loot falls on Dusk's middle 7 ticks after he dies. It drops the <b>gloves of the damned</b> (1 in 25, and on your 50th kill if you have not had them) and also rolls the normal table. The gloves have Barrows gloves' stats and double Dharok's set effect, and count as a doubled amulet of the damned for Torag's and Ahrim's sets."
      },
      differences: [
        "The tower is reached through Raulyn in the basement and cannot be left by its doors. Its outside shortcuts (the ivy and the east window) are out of reach, and the windows that lead outside refuse.",
        "No Slayer task is needed for the key or the fight (as in Raging Echoes); 75 Slayer still is.",
        "The magical chest beside the roof entrance is empty: nothing is lost on death on the isle.",
        "How often the stone ball, the blast, the rocks, the spheres and the prison come, the lightning's length and the prison's flames are guesses: the wiki gives the damage, not the timings."
      ],
      osrs: "Grotesque Guardians"
    },
    {
      id: "thermonuclear_smoke_devil", name: "Thermonuclear smoke devil", group: "bosses", tracker: ["Thermonuclear smoke devil"],
      summary: "The giant smoke devil of the Smoke Devil Dungeon: fast smoke that no prayer stops, in a smoky lair.",
      intro: [
        "The Thermonuclear smoke devil in a lair of your own. It throws smoke every 2 ticks that goes through protection prayers, and the lair's smoke hurts anyone without a mask."
      ],
      getThere: [
        "Go into the Smoke Devil Dungeon, {dir:smoke}, and head north-west to the crevice in the wall.",
        "<i>Use</i> the crevice to enter your team's lair. You need <b>93 Slayer</b> (boosts don't count) but no Slayer task. <i>Peek</i> tells you how many of your team are inside.",
        "The crevice inside the lair takes you back to the dungeon."
      ],
      team: [
        "Your team gets its own lair, with the boss and four smoke devils.",
        "The boss is not aggressive: it waits in the middle of the lair until someone attacks it, then goes for the nearest player.",
        "Wear a <b>face mask</b>, <b>gas mask</b> or <b>slayer helmet</b>. Without one, every 4 ticks you cough, take 3 damage and lose a level of Attack, Strength, Defence, Ranged, Magic and Agility, down to half your level. The smoke never takes your last hitpoint.",
        "Drops fall at its middle, and the next one appears {secs:15} after a kill. The smoke devils come back on their own."
      ],
      fights: [
        {
          id: "thermonuclear_smoke_devil", name: "Thermonuclear smoke devil",
          text: ["One attack every 2 ticks from up to 8 tiles away. It walks through players and monsters, so you can't hide it behind your team."],
          attacks: [
            { name: "Smoke", text: "Up to 8. Its Ranged against your Magic defence, so magic defence helps. It is typeless: protection prayers do nothing." }
          ]
        }
      ],
      echo: { name: "Thermonuclear smoke devil (Echo)", tracker: "Thermonuclear smoke devil (echo)", text: "Built, as it was in Raging Echoes. The boss drops the <b>Kandarin echo orb</b> (1 in 10, and always by your 10th kill if you have none); carry it and the crevice asks which you want to face. The Echo has a lair of its own, 1,200 hitpoints, and stands still. It raises 12 resonance pools round itself, then throws four sets of three orbs, one every 2 ticks and a set every 12 (ranged, magic, ranged, magic; below half hitpoints magic-ranged-magic or ranged-magic-ranged); an orb lands 5 ticks after it is thrown, and about one in seven misses. On a pool with the right protection prayer an orb does nothing; on a pool with the wrong prayer, or off a pool with the right one, half; otherwise all of it. Each pool stops one orb. Then the pools go and it charges a special for 8 ticks that hits harder the closer you stand (8 at the far wall); as it lands it prays against the style you last hit it with, and that style does a quarter of its damage. Timings, pools and these rules are from a Leagues VI recording of the same fight. It drops <b>the devil's element</b> (1 in 25, and always on your 50th kill if you have not had one) and also rolls the normal table." },
      differences: [
        "No Slayer task is needed, as for the echo bosses in Raging Echoes. Boosts still don't count towards the 93 Slayer.",
        "The lair's smoke numbers are the isle's own: the wiki only says it hurts more than the dungeon's."
      ],
      osrs: "Thermonuclear smoke devil"
    },
    {
      id: "kraken", name: "Kraken", group: "bosses", tracker: ["Kraken"],
      summary: "The Kraken of Kraken Cove: wake four tentacles and then the boss in a pool of your own, and hurt them with magic.",
      intro: [
        "The Kraken sleeps under a big whirlpool in a pool of your team's own, with four smaller whirlpools round it, each hiding an <b>Enormous tentacle</b>. Only magic really hurts them."
      ],
      getThere: [
        "Go into Kraken Cove, {dir:kraken}, and head north to the crevice in the cove's wall.",
        "<i>Enter</i> (or <i>Private</i>: every team has its own pool anyway, so no fee) to squeeze into your team's pool. You need <b>87 Slayer</b> (boosts don't count) but no Slayer task. <i>Peek</i> tells you how many of your team are inside.",
        "The crevice inside the pool takes you back to the cove."
      ],
      team: [
        "Your team gets its own pool. Nothing in it attacks until someone wakes it.",
        "<i>Disturb</i> the four small whirlpools (from up to 10 tiles away) to raise the tentacles; once none of them is still asleep, <i>Disturb</i> the big whirlpool to raise the Kraken. Before that, \"Nothing happens.\"",
        "Or use a <b>fishing explosive</b> on the big whirlpool: the tentacles rise two ticks after it lands and the Kraken two ticks after them (from 3 tiles away, 8 and 10 ticks after the throw). Leaving the pool before the tentacles rise calls it off.",
        "The pool is multi-combat. Drops fall under the player who gets them, since the Kraken is in deep water.",
        "A tentacle killed while the Kraken sleeps comes back on its own. Once the Kraken is up, killed tentacles stay dead; killing the Kraken takes the tentacles with it, and all five whirlpools come back together {secs:12} later."
      ],
      fights: [
        {
          id: "kraken", name: "Kraken",
          text: [
            "Neither the Kraken nor the tentacles ever move: they cast at you from where they are, every 4 ticks, wherever you stand in the pool.",
            "<b>Magic only.</b> Ranged hits deal a seventh of their damage (at least 1 unless they rolled 0), and melee deals nothing (\"You can't attack it properly like that.\"). They are weak to earth spells."
          ],
          attacks: [
            { name: "Kraken: fire blast", text: "Magic, up to 28 (it looks like Fire Wave). It is typeless: protection prayers do nothing." },
            { name: "Tentacle: water blast", text: "Up to 2 each (it looks like Water Wave), magical ranged (their Ranged against your Magic defence), also typeless." }
          ]
        }
      ],

      differences: [
        "No Slayer task is needed, as for the echo bosses in Raging Echoes. Boosts still don't count towards the 87 Slayer.",
        "A worn-out abyssal tentacle puts the kraken tentacle in your pack (or at your feet), not in your hand.",
        "Tridents charge with lava, smoke and steam runes as fire runes, and from the runes in your rune pouch. In the bank, <i>Configure-Charges</i> on a charged trident sets how many charges it tops up to, from the bank, when you take it out. The swamp trident's venom also works on spells cast by hand while it is wielded.",
        "Using one abyssal tentacle on another combines their attacks, up to 20,000.",
        "Not built: the rule that trident charges can't be used in dangerous PvP."
      ],
      osrs: "Kraken"
    },
    {
      id: "corporeal_beast", name: "Corporeal Beast", group: "bosses", tracker: ["Corporeal Beast"],
      pvp: "revenantCaves",
      summary: "The Corporeal Beast in a lair of your own off the Revenant Caves: big magic hits, the stomp and the dark energy core.",
      intro: [
        "The Corporeal Beast, with its full fight, in a copy of its lair for your team. It has 2,000 hitpoints. Melee and ranged hits do <b>half damage</b>, unless the hit is a stab with a spear, a halberd or Osmumten's fang. Magic does full damage."
      ],
      getThere: [
        "Go into the Revenant Caves (entrance {dir:revenant}). The Beast's cave is against the south wall of the big cavern west of Spindel's lair door. <i>Enter</i> it to crawl into your team's lair, for free. You can't go in while you are in combat.",
        "You arrive in the lair's lobby. The passage to the east takes you into the Beast's room (<i>Go-through</i>); <i>Peek</i> at it to hear how many of your team are in there. The cave in the lobby takes you back to the Revenant Caves."
      ],
      team: [
        "Your team gets its own lair. The Beast only attacks players in its room, and does nothing while the room is empty.",
        "If the room is left empty it heals: 75, then 85, 95 and so on every 7 ticks, and everyone's damage count is wiped. With 8 or more of you in the room it heals 5 a player every 7 ticks.",
        "The player who did the most damage gets the drops. An overlay in the room shows your damage so far.",
        "It comes back {secs:50} after a kill for whoever is still in the lair."
      ],
      fights: [
        {
          id: "corporeal_beast", name: "Corporeal Beast",
          text: [
            "An attack every 4 ticks, from up to 15 tiles away. Beside one of its sides (not a corner) it swipes 40% of the time; otherwise it picks one of its three spells.",
            "Drained stats come back a level every 20 ticks."
          ],
          attacks: [
            { name: "Melee swipe", text: "Up to 33, only when you stand beside it. Protect from Melee blocks it." },
            { name: "Magic", text: "Up to 65. Protect from Magic only takes a third off every spell, the splits included." },
            { name: "Draining magic", text: "Up to 55. Any hit that lands, even a 0, drains 1-2 Magic or Prayer and heals the Beast by half the damage. The spectral spirit shield halves the drain." },
            { name: "Splitting magic", text: "Up to 40 on the tile it aims at (30 beside it), then six splits land within 3 tiles for up to 30 (20 beside them). They hit anyone standing there, not only the target." },
            { name: "Stomp", text: "Every 7 ticks, anyone standing under the Beast takes 30-51, whatever their prayer." },
            { name: "Dark energy core", text: "A hit of 32 or more has a 1 in 8 chance to call it out (and below 1,000 hitpoints, each of the Beast's attacks does). Every 2 ticks it takes 5-13 from each player beside it and heals the Beast by as much; with nobody beside it, it jumps to another player. Poison stuns it once until its next jump. It has 25 hitpoints." }
          ]
        }
      ],

      differences: [
        "Every lair is private and free: there is no ironman room, no clan portal and no Abbot Langley to make the shields for you.",
        "The melee swipe's type (crush) and the time a stunned core takes to drain you are guesses."
      ],
      osrs: "Corporeal Beast"
    },
    {
      id: "alchemical_hydra", name: "Alchemical Hydra", group: "bosses", tracker: ["Alchemical Hydra"],
      summary: "The four-headed hydra of the Karuulm Slayer Dungeon: four forms, coloured vents, poison, lightning and fire.",
      intro: [
        "The full Alchemical Hydra fight in a chamber of your own behind the Alchemical door. It loses a head at 75%, 50% and 25% of its 1,100 hitpoints and changes form each time: serpentine (green), electric (blue), flame (red), then enraged."
      ],
      getThere: [
        "Go into the Karuulm Slayer Dungeon (entrance {dir:karuulm}) and make your way to the Alchemical door at its east end.",
        "<b>The dungeon is extremely hot</b>: outside the cool chamber where the elevator lands, you take 4 damage every tick unless you wear boots of stone, boots of brimstone or granite boots.",
        "<i>Open</i> (or <i>Quick-open</i>) the door to enter your team's chamber. You need <b>95 Slayer</b> (boosts don't count) but no Slayer task. Inside, the door is jammed while the Hydra lives and lets you out once it is dead. Teleports always work."
      ],
      team: [
        "Your team gets its own chamber. The Hydra keeps one target: it stays put while they are within 4 tiles of it and walks after them otherwise.",
        "Drops fall at its middle. It comes back {secs:43} after a kill for whoever is still inside.",
        "After a kill everyone in the chamber is told how long the fight took and their personal best."
      ],
      fights: [
        {
          id: "alchemical_hydra", name: "Alchemical Hydra",
          text: [
            "An attack every 6 ticks from up to 10 tiles away (every 4 when enraged). It uses three attacks of one style, sways its heads and switches between ranged and magic. Enraged, it switches every attack.",
            "Its 4th attack in each form is that form's special, then every 10th after.",
            "<b>The vents.</b> The first three forms are shielded: your hits do a quarter of their damage. The three vents in the room erupt every 8 ticks. Lure the Hydra onto the right vent to break its shield: <b>red</b> for the serpentine form, <b>green</b> for the electric form, <b>blue</b> for the flame form. Any other vent under it makes it hit harder.",
            "It can't be killed before it is enraged (it stops at 1 hitpoint and changes form), and it can't be hurt while it changes."
          ],
          attacks: [
            { name: "Ranged and magic", text: "Up to 17 a head when two heads attack (the serpentine form, and the electric form's magic), up to 35 from one head (the electric form's ranged and the flame form), up to 55 enraged. Pray against the style." },
            { name: "Poison (serpentine and enraged)", text: "Five blobs, the first on your tile. Each splashes a 3x3 that poisons you and leaves a burning pool for 13 ticks. Move off." },
            { name: "Lightning (electric)", text: "A ball lands in the middle of the room and four currents close in on you for 12 ticks. One that reaches you hits and binds you." },
            { name: "Fire (flame)", text: "It walks back to where it spawned and stuns everyone, breathes a wall of fire to either side of you, then sends a fire down the gap that follows you. The fires stay 56 ticks and burn for 5 every 5 ticks." }
          ]
        }
      ],

      differences: [
        "No Slayer task is needed. Boosts still don't count towards the 95 Slayer.",
        "Otto swaps spears for hastae straight away: no Barbarian Training. The Lithkren machinery stands by the Hydra's door instead of in the Lithkren Vault.",
        "The bonecrusher is sold in the Slayer shop and needs no ectotokens or charges.",
        "A few messages (the boots, the helmet, the necklace) are guesses. No Combat Achievements."
      ],
      osrs: "Alchemical Hydra"
    },
    {
      id: "hespori", name: "Hespori", group: "bosses", tracker: ["Hespori"],
      summary: "The Farming boss: grow a Hespori seed in your patch in the cave beside the farm, dig at it, and fight it in a cave of your own.",
      intro: [
        "The Hespori grows from a <b>Hespori seed</b> in the Hespori patch, which is in a cave beside the isle's farm. On the isle it is fully grown the moment you plant it. Hespori seeds turn up while you farm: about 1 in 25 times you finish harvesting a patch or check a crop's health."
      ],
      getThere: [
        "Use the cave entrance beside the farm, {dir:hespori}. You need <b>65 Farming</b> (boosts count).",
        "Plant a Hespori seed in the patch (a seed dibber helps), then <i>Harvest</i> it with a spade in your pack to wake it.",
        "The cave's exit takes you back to the farm."
      ],
      team: [
        "Every player gets a cave of their own, even on a team, because your farm patches are your own.",
        "When it dies your patch shows the dead plant. <i>Clear</i> it with a spade for <b>12,600 Farming experience</b> and the drops (into your pack, or at your feet if it is full). Kills count when it dies; you can leave and come back to clear it."
      ],
      fights: [
        {
          id: "hespori", name: "Hespori",
          text: ["It stays in its patch and attacks every 6 ticks wherever you stand."],
          attacks: [
            { name: "Spores", text: "Ranged, two hits of up to 8. Protect from Missiles lets a quarter through (up to 2 each)." },
            { name: "Wave", text: "Magic, up to 14. Protect from Magic lets a quarter through (up to 3)." },
            { name: "Entangle", text: "Every 50 ticks: \"Hespori entangles you in some vines!\" You can't move or attack for 10 ticks, then take 40+ damage. Click to move or attack six times to break free first." },
            { name: "Flower buds", text: "Four buds open at the start, at 66% and at 33% of its hitpoints. While any is open it takes no damage, and a hit that would take it past the next mark stops there. Each bud dies to one hit of anything." }
          ]
        }
      ],

      echo: { name: "Hespori (Echo)", tracker: "Hespori (echo)", text: "Built, as it was in Raging Echoes. Carry the <b>Kourend echo orb</b> and the cave entrance asks which you want to face; the Echo needs no seed but empties your patch (a planted seed is lost). It rises a few ticks after you arrive, with 900 hitpoints and 14 flowers: a W of five on the north and south sides and four on the east wall. At 75% and 25% all of them open: the north and south ones pray against magic and missiles (kill them with melee), the east ones against melee. At 50% the east ones and four to six others open, all praying against melee. Flowers can be attacked again at once. Its spores hit like the normal one's; its large magic projectile hits up to 52 unless you pray against it as it lands, and it casts none while flowers are open. With its spores it sometimes lobs a slow seed at your quarter of the cave, which bursts for 30+ on anyone still there. Clear the dead Echo with a spade for its drops: the Hespori's table plus <b>Nature's reprisal</b> (1 in 15, and always on your 30th kill if you have not had one), a two-handed weapon that fights with melee, ranged or magic (pick the style like a salamander) from up to 7 tiles away. Charge it with a nature rune and five earth runes a charge (up to 5,000); each attack uses one." },
      differences: [
        "The Hespori grows at once, and its seeds come from farming on the isle (in the main game they come from farming contract seed packs).",
        "The cave is your own copy, entered from beside the isle's farm instead of the Farming Guild.",
        "The entangle's timing, and several of the Echo's details (where its flowers stand, how often its seed comes), are the isle's guesses where the wiki gives none."
      ],
      osrs: "Hespori"
    }
  ]
};
