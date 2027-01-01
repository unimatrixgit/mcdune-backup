# DuneRealms Central Pack (overlay)

One Dune-themed, futuristic item/block pack for every server. Palette from dunerealms.com: desert-night green, sand gold, spice orange, Fremen blue, Ixian cyan. All art is original (procedural, see `DuneRealms-Pack-Source.zip`); no film props, logos or portraits.

## What is inside
| Group | Ids | Count |
|---|---|---|
| Currency (names match the live pack 1:1) | `dunerealms:currency/coin_001 … coin_2dm`, `note_5 … note_5000`, `note_0_house`, `note_0_leto` | 21 |
| Spy Module | `dunerealms:spy_module` | 1 |
| Equipment (tools, weapons, armour, elytra x 6 quality tiers) | `dunerealms:equipment/<quality>_mk<N>_<type>` | 224 |
| Extra icons | `spice_common/smuggled/dense/refined`, `water_vial`, `smugglers_water_vial`, `imperial_codex` | 7 |
| Legacy ids (old GUI builds) | `dunemark_*`, `planet_*`, `office_*`, `drgui_transparent` | 15 |
| Blocks | `spice_block`, `smuggled_spice_block`, `contaminated_spice_block` (+ item defs) | 3 |
| Vanilla overrides | `dried_kelp_side/top/bottom` (the spice-block carrier), `suspicious_sand_0..3` | 7 |
| Item-card frame | `textures/gui/sprites/tooltip/dune_{background,frame}.png` (+ .mcmeta) | 2 |

Equipment types: sword, pickaxe, axe, shovel, hoe, bow, crossbow, mace, trident, helmet, chestplate, leggings, boots, elytra. Valid quality/mark pairs follow `EquipmentLoreStyle.valid()`: marks 0-2 common, 3-5 uncommon, 6-8 rare, 9-11 very_rare, 12-14 legendary, plus mythic mk14. Pips in the corner show the step inside the tier.

## How to use it (overlay, not a replacement)
Copy this folder's `assets/` over the existing network pack (`network/resource-pack/shared/`). It does NOT contain the card-art atlases or `font/card_art.json`; those stay as they are.
It overwrites: the 21 currency textures/models, `spy_module`, and the two tooltip sprites. Everything else is additive.

## What works without plugin changes, and what needs a hook
- Works if the plugins already set the item model: currency, Spy Module, old planet/office/dunemark ids.
- Item-card frame works through the existing `tooltip_style` component.
- Spice-block carrier and suspicious sand change on every server, because they retexture vanilla blocks.
- Needs a one-line hook (`meta.setItemModel(new NamespacedKey("dunerealms","equipment/<quality>_mk<N>_<type>"))`): all tools, weapons and armour. Today only netherite armour in the design preview sets an equipment model. `spice_*`, `water_vial`, `imperial_codex` and the three block ids also need an item-model hook.

## Not verified / known limits
- Not loaded in a real client. Nothing here has been seen in-game, on Bedrock, or through the Geyser converter.
- `pack.mcmeta` declares pack_format 64 with supported_formats 46-99; the production client version was not confirmed.
- Dried kelp blocks become spice blocks for every player, including ones made by crafting, on all servers including the lobby.
- Worn armour and entity textures (sniffer, husk, zombie) are unchanged; item models only change inventory/hand icons.
- `note_0_leto` is an abstract worm-coil design, not a portrait.
