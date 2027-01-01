# Native item definitions

Install these exact files in `plugins/ExecutableItems/items/` and use `ei reload`.
Existing player-created items, including `Spice.yml`, are not replaced.

- `dr_imperial_codex`: native SCore-built menu item. Its right-click activator
  uses `SUDO drgui`, the ordinary player command, without granting OP or permissions.
- `refined_spice`: Rare, enchanted-glow consumable using the existing spice pouch
  sprite in a lavender shade. The native eating animation is three seconds and
  consumes one item. Successful consumption gives 60 seconds of Night Vision I,
  Speed II and Glowing. SCore follows the player UUID with sand particles for
  1,200 ticks. No separate timer or scripted effect plugin is needed.

The supplied sound label `sniffer_sniffing_found` is mapped to the actual server
sound `ENTITY_SNIFFER_SNIFFING`; that label itself is not a Paper sound constant.

Native give example: `ei give unimatrix999 refined_spice 1`.
Gameplay consumption is a manual live test; loading the configuration alone does
not prove that a player has consumed an item.

The `spice_refined.png` asset was edited with the built-in image generator from
the actual live pack's `spice_common.png`. Prompt: preserve the pouch silhouette,
tan leather, gold clasp, cords, pixel style and transparency; change only orange
spice granules to pale violet/lavender with blue-violet shadows; no text, extra
objects, border, backdrop or external glow.
