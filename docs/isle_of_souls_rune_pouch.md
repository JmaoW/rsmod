# Rune pouch

`content/other/rune-pouch`: the Rune pouch, Divine rune pouch and their `(l)` versions.

**Sources:**
- this cache (rev 233): the scripts named below;
- TSPS's rsprox captures (rev 224-241), in `tsps/server/plugins/items/runepouch/` and its `docs/rune-pouch.md`;
- the OSRS Wiki: "Rune pouch", "Divine rune pouch".

## Storage
The runes are kept on the player, not on the item. Slot N is varbit `rune_pouch_type_N` (a key of
enum 982, the same as the compact rune id) and varbit `rune_pouch_quantity_N` (up to 16,000).
There are three slots, or four with the divine pouch. The spellbook, `MagicRuneManager`, the
pouch screen and the bank all read these varbits, and they save with the player.

## The pouch (`RunePouchScript`)
- **Open** shows the rune_pouch screen (interface 190): ops 1-6 and 10, quantity buttons, Withdraw-X / Store-X, dragging.
- **Using a rune on the pouch** stores the whole stack, up to 16,000 a slot.
- **Empty** puts every rune back in the inventory.
- **Spells** take runes from the pouch for whatever the inventory doesn't cover.

## The pouch in the bank (`RunePouchBankScript`)
**Configure** (op 1 on the pouch in the bank's inventory panel) switches the side panel to the pouch:
- the client does this by itself: cs2 `bankside_switchview` sets varbit `bank_viewcontainer` to 3, or 4 for the divine pouch, and varp `bank_viewcontainer_obj` to the pouch;
- the server sets the same vars (the bank publishes `BankObjEvents.SideView`) and enables the panel's ops, which aren't in the cache;
- opening the bank sends both vars back to 0 / -1 outright, since the client may have changed them without the server knowing.

| Part | What it does |
|---|---|
| `bankside:runepouch_top`, comsub N = pouch slot N | Banks the rune: op 1 the bank's left-click quantity, 2 one, 3 five, 4 ten, 5 the bank's X, 6 asks for X, 7 all, 10 examines (cs2 4881). Dragging one rune onto another swaps the slots; the client swaps its own varbits (cs2 4882), so the server does too. |
| "Deposit runes" | Banks every slot. |
| "Dismiss" | Back to the inventory (also client-side). |
| Withdrawing a rune from the bank | Goes into the pouch instead (Wiki), up to 16,000 a slot. The bank publishes `BankObjEvents.ViewWithdraw` while `bank_viewcontainer` is above 0. |
| The pouch's own op 9 in the bank | Banks every slot (`BankObjEvents.SideExtraOp`). |

**Loadouts:** rev 233 has four, a to d, without names. Rev 241 has ten with names.
- **Storage:** per slot, a rune (6 bits) and a limit (14 bits) in the client's own varbits `rune_pouch_loadout_<letter>_rune<N>` / `_cap<N>`. A few are split into `_bitsa`/`_bitsb`/`_bitsc` parts, low bits first (cs2 4896 writes them, 4895 reads them). `RunePouchLoadouts` packs them.
- **Setting a slot:** clicking a loadout slot (`runepouch_loadout_<letter>`, comsub N = slot N, cs2 4885) opens the client's own rune picker. Its answer comes back as RESUME_OBJDIALOG (cs2 4877), which the server waits for with `ProtectedAccess.awaitObjDialog`. "Empty slot" answers with `pattern_lime_dummy` and clears the slot. A rune clears the limit, then "<Rune>: Set a quantity limit? (1 - 15,999, or 0 for no limit)" is asked (captured).
- **Load:** banks the pouch's runes, then fills each slot up to its limit (16,000 with none), from the inventory first and then the bank. If a slot finds fewer than its limit (or none, with no limit): "Your pouch could not find sufficient runes."; otherwise "Loading pouch load-out N..." (captured).

## Picking runes into the pouch (`RunePouchPicking`)
All-settings 306, "Rune-picking behaviour" (varbit `take_runes_toggle`, struct 4448): "When enabled,
runes you pick up from the ground or make during Runecrafting will attempt to go into your rune pouch,
if it contains matching runes."
- **Matching only:** a rune goes in only if a slot of the carried pouch already holds it, up to 16,000;
  the rest goes to the inventory. An empty slot is never filled this way. With all of it going into the
  pouch, no inventory space is needed.
- **Where:** the ground "Take" (`ObjTakePlugin`), Telekinetic Grab, and the runes an altar makes
  (`Runecrafting`, normal and combination runes). Each asks `ObjIntakeHooks` (api/player), which the
  pouch registers with.
- **The toggle:** the client flips it with a client-side `set_varbit`, so the patched
  `[proc,settings_clicked_toggle]` (`tools/cs2/gen_settings_toggle_patch.py`, packed by isle-of-souls
  `LevelUpScripts`) sends `pickrunes <value>`; Ammo-picking (305) sends `pickammo <value>` the same way.
  The login module's `PickingSettings` keeps both. Both start on (vanilla: off), once: bit 30 of their
  varp 1598, which no varbit reads, marks that the defaults were given.

## Ours
- **Messages:** "You don't have enough inventory space." when withdrawing from the pouch, and "You don't have enough space in your bank account." when the bank can't take a rune.
- **Two pouches carried:** if more than one is carried (spawned), the one with the most slots counts.

## Not built
- **Deaths:** a PvP death emptying the pouch for the killer; the "Always empty rune pouches on death" setting.
- **Not checked in the client:** the panel, the picker, the loadouts and the picking toggle are tested on the server only.
