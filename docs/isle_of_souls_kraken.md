# The Kraken on the Isle of Souls

Built 2026-12-04. Code:
- `content/areas/misc/isle-of-souls/.../kraken/` (`Kraken.kt`, `KrakenScript.kt`,
  `KrakenItemsScript.kt`, `KrakenConfigs.kt`)
- `tasks/LeagueKrakenTasks.kt`
- the tridents in `content/other/special-attacks/.../magic/` (`Tridents.kt`, `TridentWeapons.kt`,
  `TridentCharging.kt`) and `configs/TridentRefs.kt`

Tests:
- `KrakenRunTest` (isle integration, 19 cases)
- `TridentTest` (special-attacks integration, 11 cases)
- one case in the drop-tables module's `OsrsDropDataTest`

Sources: the OSRS Wiki pages for the Kraken, Enormous tentacle, Trident of the seas and swamp,
Abyssal tentacle and Lieve McCracken. tsps `server/plugins/bosses/kraken` (Leagues VI recordings)
supplied the explosive timings, the casts' look and the respawn behaviour.

## What you decided

- Each team gets its own pool, as for the Thermonuclear smoke devil. The public boss whirlpool and
  the four tentacle whirlpools are removed from the map spawns (`underground.toml`, and
  `tools/spawns/exclusions.txt` rect 2269,10022 to 2290,10044 so a re-import leaves them out).
- To get in you need 87 Slayer (the real level: boosts don't count). No Slayer task is needed.
- The full tsps fight.
- All the extras: the wiki drop table, the pet, the kill count, a working Trident of the seas (with
  its enhanced and toxic forms), the abyssal tentacle recipe, and league tasks 718, 722, 728, 729,
  730, 716, 720 and 545.

## The way in

- **The crevice** in the north of Kraken Cove (`slayer_cave_kraken_boss_entrance`):
  - *Enter* and *Private* both take the team into its pool. *Private* says that no fee is needed.
  - *Peek* counts your team inside.
  - Squeezing through plays the crawl for 2 ticks.
- **Inside**, you arrive at 2280,10022 (template copy of zones 283/1252, 5x4).
- **The crevice inside** (`..._exit`, *Use*) takes you back to 2280,10016 in the cove.

## The fight (`Kraken.kt`)

- **Waking it:**
  - *Disturb* works from up to 10 tiles away.
  - Disturbing a small whirlpool raises its Enormous tentacle, which attacks whoever disturbed it.
  - The big whirlpool only raises the Kraken once none of the four tentacles is still asleep.
    Before that it says "Nothing happens.".
- **The fishing explosive**, used on the big whirlpool:
  - It lands at client cycle 46 + 35 per tile of distance (the tsps captures).
  - The tentacles rise 2 ticks after it lands (rounded up to a tick), and the Kraken 2 ticks after
    the tentacles. From 3 tiles away that is 8 and 10 ticks after the throw.
  - A second explosive thrown while the first is in the air does nothing and is not used up.
  - If the thrower leaves before the tentacles rise, the wake is called off.
- **Attacks:** neither the Kraken nor the tentacles ever move. Each casts every 4 ticks at its
  target from anywhere in the pool.
  - The Kraken: magic, typeless, up to 28. It looks like Fire Wave.
  - A tentacle: "magical ranged" (their Ranged level against your Magic defence), typeless, up
    to 2. It looks like Water Wave.
- **Magic only** (`KrakenScript.styleRules`). This applies to the Kraken, its tentacles and the
  cave krakens.
  - A ranged hit deals a seventh of its damage. It never drops below 1 unless it rolled 0 (Mod Ash).
  - Melee deals 0, with "You can't attack it properly like that.". Melee is blocked with
    `reachable = true`, so a halberd still swings, as on the wiki.
- **Deaths:**
  - A tentacle killed while the Kraken sleeps comes back as its whirlpool after its type's respawn
    time, or 25 ticks if the type has none.
  - Once the Kraken is up, a killed tentacle stays dead.
  - Killing the Kraken takes the tentacles with it. All five whirlpools come back together 10-14
    ticks later, scaled by the event's respawn speed.
- **Drops** fall under the hero (the player who did the most damage). The wiki's loot tile is
  blocked in our collision data, since the Kraken lies in deep water.
- **Multicombat:** the pool is already a multiway area in the area data.

## Drops (`isle.toml`)

- The wiki table, at Drop Rates V2 rates. The 128ths add up to the whole table.
- The full trident (`tots`, 1/512) and the kraken tentacle (1/400) are rolled separately on the
  wiki, so they are tertiary lines here. Both are boosted: the trident is marked in `isle.toml`,
  the tentacle by `boosted.toml`.
- Also tertiary: an elite clue 1/500, a jar of dirt 1/1000 and the Pet kraken 1/3000.
- Brimstone keys are left out, because the isle has no Konar.

## Items

- **Tridents** (`TridentWeapons` / `TridentCharging`):
  - **Cost of one charge:** a death rune, a chaos rune, 5 fire runes, plus 10 coins (seas) or 1
    Zulrah's scale (swamp).
  - **Combination runes and the rune pouch** (`TridentMaterials`): lava, smoke and steam runes
    count as fire runes, one for one, and runes in a rune pouch count when charging by hand.
    Elemental staves and the Fountain of Rune don't. Plain runes go first, then the pouch, then
    combination runes. Uncharging always gives back fire runes.
  - **Configure-Charges at a bank:** with the bank setting "Bank item options" on, a charged trident
    in the bank shows Configure-Charges. It sets how many charges that kind of trident should have
    when it leaves the bank (0 turns it off; kept per player in the varps
    `trident_bank_charges_*`). Withdrawing a charged trident then tops it up to that, paid from
    the bank. If the bank runs short it charges what it can and says so. It never takes charges
    off, and uncharged tridents are left alone.
  - **Capacity:** 2,500 charges, or 20,000 for an enhanced trident.
  - **Magic level:** 75 for the seas trident, 78 for the swamp trident.
  - **Max hit:** Magic/3 - 5 (seas) or Magic/3 - 2 (swamp), raised by magic damage bonuses.
  - **Venom:** the swamp trident envenoms one hit in four, using the blowpipe's rule. That also
    applies to combat spells cast by hand (`TridentVenom`, from the new `SpellHit` event) while a
    charged swamp trident is wielded; those use no charges.
  - **Charge warnings:** a message every 100 charges. The last charge swaps the trident to its
    uncharged form and stops the fight.
  - **The Kraken's `tots`** stores no charges. It counts as 2,500 until it is first used, checked
    or uncharged, and then it becomes `tots_charged`.
  - **Uncharging** gives back the runes (and scales for the swamp trident), never the coins.
  - Charges are kept in the new varobj `trident_charges` (bits 0-14).
- **Abyssal tentacle:**
  - Made by using a kraken tentacle on an abyssal whip, after the wiki's warning.
  - It counts attacks in `charges_16383`, and only melee attacks count.
  - Using one tentacle on another combines their attacks, up to 20,000. The one used is destroyed.
    If the two together would hold more than 20,000, nothing happens, so no attacks are lost.
    Attacks above 10,000 are kept in the varobj `abyssal_tentacle_extra_attacks` (bits 14-27) and
    are used first.
  - After 10,000 attacks the whip is gone and the kraken tentacle goes to the pack, or to the floor
    if the pack is full. This is a deviation: the wiki leaves the tentacle in the hand.
  - *Check* and *Dissolve* work.
- **Toxic trident:**
  - Made with a magic fang on an uncharged trident (normal or enhanced). It needs a chisel and 59
    Crafting, and completes task 545.
  - *Dismantle* gives the fang back.
- **Lieve McCracken** stands at 2274,9989, facing east, and is spawned at startup.
  - She enhances an uncharged trident or uncharged toxic trident for 10 kraken tentacles.
  - Enhancing a trident of the seas completes task 720.
  - She refuses charged tridents.

## Tasks

| Task | What completes it | Where |
| --- | --- | --- |
| 718 | Defeat a cave kraken | `LeagueKillTasks` |
| 728, 729, 730 | 50, 150 and 300 Kraken kills | team counters `isle_count_kill_kraken_*` |
| 722 | Equip any trident of the seas form | `LeagueKrakenTasks` |
| 716 | Equip an abyssal tentacle | `LeagueKrakenTasks` |
| 720 | Enhance a trident | `KrakenItemsScript` |
| 545 | Craft a toxic trident | `KrakenItemsScript` |

The client struct ids are enum keys 656-663.

## Guesses and left out

- **Guesses:**
  - The tentacle's fallback return time of 25 ticks is tsps' figure.
  - The cast height is 92 and the explosive launch height is 96, both from captures.
  - Lieve's dialogue is our own wording.
- **Not built:** the wiki's rule that trident charges can't be used in dangerous PvP. (Rune
  pouches can be filled since 2026-12-13, see [isle_of_souls_rune_pouch.md](isle_of_souls_rune_pouch.md).)
- **Our own wording:** the Configure-Charges prompt and messages, the bank shortfall message and
  the tentacle combining dialogue. The wiki doesn't quote them.

## The bank's item ops (rev 233)

The client's script 669 gives an item in the bank these ops: 1-8 withdraw, 9 Configure-Charges,
10 Placeholder, 11 Examine. The server used to read 9 as Placeholder and 10 as Examine, so
Placeholder examined the item and Examine sent nothing. Both are fixed: `If3ButtonHandler` now
accepts op 11, and the bank enables it. The client shows Configure-Charges only for objs with
param 2257 (the charged forms of most charged items), and only while varbit
`bank_bankops_toggle_on` is set. The client flips that varbit itself, and the server now keeps it
too. Any module can handle Configure-Charges and withdrawals through `BankObjEvents`.

## packCache and client checks

`packCache` is needed for:
- the `trident_charges` varobj
- the `isle_count_kill_kraken_*` varps (sym ids 65079-65081)
- the `kraken_tick` timer
- the NpcEditor edits (no chase, a range of 20, 16 hero slots)
- the trident charged/uncharged params
- the `npcs.toml` defences, venom, cannon and Earth weakness
- the task enum keys
- the `trident_bank_charges_*` varps (sym ids 65066-65069)

Tests ran against a sandbox copy of `.data`.

Client checklist:
- The crevice options, and the crawl through it.
- The whirlpools sit in the water.
- The tentacles and the Kraken rise with their animations.
- The explosive flies and lands at the right time.
- The Fire Wave and Water Wave casts and impacts.
- The trident's cast and projectile.
- Lieve stands near the cove entrance.
- The task window lists the eight tasks.
