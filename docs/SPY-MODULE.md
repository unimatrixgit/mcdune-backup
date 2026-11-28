# Spy Module (Smuggler / Spy ability)

Status: written without compiling or testing. Needs a build and a two-player test.

## Recipe (cookbook)
Shapeless, crafting table. Unlocked in the recipe book when a player accepts a smuggler contract.

| Ingredient | Item | ei-id |
|---|---|---|
| Egg | Weirding Module (MK III) | `jerboa_egg` |
| Orange dye | Smuggled Spice | `smuggled_spice` |
| Clay ball | Jerboa Hide Paste (MK II) | `jerboa_hide_paste` |

Result: **Spy Module**, Uncommon, MK IV (highest ingredient MK + 1), ei-id `spy_module`, item model `dunerealms:spy_module`.
Recipe key `dunenpc:spy_module`. A spy quest can call `SmugglerCover.unlock(player)` to grant it as well.

## Active
Throw the egg at a player. It does no damage, knockback, sound or message to them. The thrower looks like the target
(armour, main hand, off hand) to every player within `spy.view-distance` blocks. Cosmetic only. 3 s cooldown.
Cover ends on attacking, being hurt, death, quit, world change, or after `spy.duration-seconds` (180 s).

## Passive: Quiet Contacts
Per completed smuggling run: +2% payout (max +10%, paid as an extra deposit after the Trust levy) and +10 s cover time (max +120 s).
Runs are stored on the player as `dunenpc:smuggler_runs`.

## Not done
- No `item-templates.json` entry (avoids breaking catalogue tests); add it so the catalogue lists the item.
- `DuneResourcePack.zip` is not rebuilt; only the source assets were added.
- No spy quest exists yet.
