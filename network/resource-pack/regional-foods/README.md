# Regional foods and Dune workstation art

This overlay extends the immutable `6f7d2db1cc810478f4534dfb6e82180522c9cd64` network pack. Its SHA-1 is `db7cf8ecf926afcf71b352fcf7852468c7b223b2`. Never replace that published archive in place.

The baked PNGs were authored with built-in ImageGen, then mechanically cropped, sized and bound to native UV/alpha layouts. `manifest.json` pins every overlay byte. `art-contract.json` records the 137 new item identities; shared curd and must aliases deliberately reuse artwork. The three inedible resource models `salted_cabbage`, `white_beet_vodka_wash` and `red_beet_vodka_wash` have separate model identifiers so Geyser can distinguish them from edible products.

The overlay includes food, wine, seeds, twenty crop stages, three kitchen machines, futuristic workstations and redstone machines, all non-spruce doors/trapdoors, DuneChests assets, distinct vanilla/custom Ender Chests and additive gold building models. Spruce door, trapdoor and inventory artwork remains unchanged. Existing animation metadata is preserved. The items atlas here is a fragment: the build helper unions its sources with the existing atlas, including the previously installed hazelnut and workshop sprites.

Gold placed meshes use standard model coordinates and no display transform. Door halves and the trapdoor panel occupy `[0,0,0]..[16,16,3]`, facing north. The bar post occupies `[7,0,7]..[9,16,9]`; the north arm occupies `[7,0,0]..[9,16,8]`. Native code supplies orientation, opening, hinge and connection transforms. Inventory identities remain `dunerealms:building/golden_door`, `golden_trapdoor` and `golden_bars`.

Java pack assembly and the retained DuneMenus artwork cache use the same overlay. Cache assembly modifies artwork entries only, never native classes. Strict closure validation can use the Minecraft 26.2 client archive to resolve vanilla parents and textures.

Bedrock builds use the final shared cookbook and actual native food policy. Apply the native solid-food +2 nutrition/+2 saturation bonus exactly once, capped at 20; resources remain inedible. Existing cooking mappings must be replaced with their explicitly updated equivalents, not installed twice. The additive mapping supplies new item/crop icons and food components. It does not supply custom Bedrock 3D block or ItemDisplay geometry; native connected-client appearance requires separate acceptance.

Publish only under a new immutable source-bound pack URL and matching source pin. Runtime changes belong to the coordinated release: close joins, obtain clean native player/world saves and released profile locks, install and verify, then reopen. This artwork package itself performs no host operations.
