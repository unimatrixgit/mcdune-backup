# Arrakis artwork

Original artwork generated with the built-in image tool on 2026-11-23, then
resized with nearest-neighbour sampling to native Minecraft texture sizes.
No third-party rat pack is redistributed. Entity UV references are the native
Minecraft 1.21.8 rabbit and wolf atlases. These are texture replacements on
native geometry, not custom entity models or an OptiFine dependency.

`jerboa.png` recolours the rabbit atlas into sandy tan/cream with dark eyes and
pink ears. `worm_pet.png` recolours the wolf atlas into sandy segmented chitin
with amber eyes. The five 32px item sprites depict raw meat, cooked meat, hide,
spice-enriched stew and a corked water vial in the same pixel-art palette.

Build the two packs with `tools/build-ecology-packs.py OUTPUT_DIRECTORY`.
Item definitions use `dunerealms:ecology/ITEM_ID`, leaving ordinary vanilla
items unchanged. Creature textures are a separate pack: the GUI removes that
exact layer outside Arrakis, including after a proxy transfer. Both layers
coexist with the existing House and MCGUI packs. `/drgui pack` requests them.

The connector applies item models in the shared metadata stamp, including
recipe prototypes and drops, so item art does not create inconsistent furnace
results. Existing executable item identity, grade, effects and recipes remain
authoritative.

Approved release pack hashes (SHA-256):

- Items v1: `33985ae1bf35fc549095f5ee0ed95c9e9ba753707bb5030223394141a7c87947`
- Creatures v1: `46799e05abff6ed61ab3ab03e4ce1d128d0102fdb60609533a0f7eaaee668ee8`

Rebuilding with another ZIP implementation may change compression bytes.
Publish an immutable version and update both SHA-1 pins in EcologyArtwork
when rebuilding; never replace a public ZIP under an existing pinned URL.

### Modern-client correction (2026-11-23)

Minecraft 26.x resolves rabbits as `rabbit/rabbit_gold.png` (adult 64×64)
and `rabbit/rabbit_gold_baby.png` (baby 32×32), rather than the legacy
`rabbit/gold.png` atlas. Creatures v2 includes both native layouts and every
rabbit variant. The modern atlases preserve the native UV islands and use a
darker ochre/cream palette; geometry remains the native rabbit model.
The separately pinned item pack remains v1.

Creatures v2 deployed SHA-1: `1ca3b97ecd2882f5277c3d2b42b0ec18d13ed2cf`.
SHA-256: `1f9a7462cd380d5830ff42297ed0deb7d56854d4c3d82186e3560c925f48f82c`.
As before, alternate ZIP implementations produce different archive hashes.

The Arrakis wildlife filter must preserve non-Mob living entities: MCGUI's
Mannequin camera and ArmorStand seat are presentation entities, not wildlife.
Its load-time cleanup previously removed these one tick after opening a view.
