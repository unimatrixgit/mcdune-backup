# Dune materials for the vanilla set

Owner direction: familiar Minecraft shapes with Dune materials; ores and ingots use a stronger futuristic design inspired by Dune II (1992). This extends the existing procedural artwork system. It does not contain copied game sprites or Xeindom/XAE artwork, and does not claim thousands of independently hand-drawn images.

## Coverage and provenance

The pinned official 26.3 client supplies the catalogue and UV references (SHA1 e877b6a07acd633fb3bb475002175cec036e7b87). The 26.2 client is independently pinned at 2dc72797acbc1b63fc16a11c4ac393605f453754. Two older item reference images are retained with hashes in compatibility.json; neither game JAR is committed.

The layer contains 2,289 generated PNGs. All 831 primary item textures and 1,300 block textures are accounted for, including seven spice carrier textures retained from the protected central layer. Necessary chest, banner, shield, conduit, decorated-pot, bell, enchantment, shulker-box and trident sheets are included. Two older item paths are included in the same ZIP. No new artwork version overlay is needed.

Seven iron/gold/copper/netherite ingot and raw-metal icons and eighteen ore textures use futuristic industrial designs. Other item silhouettes and alpha masks remain unchanged at twice the source resolution. Dyes, biome tint masks, animation timings, clock/compass frames and device states remain functional. Four native inventory trim templates and their original palette permutations remain unchanged.

Worn armour, general mobs, vehicles, player/head identities and dynamic maps are outside this layer. Shulker-box textures share the shulker shell renderer, so that shell receives the same material finish. Existing custom equipment, card atlases, fonts and MCGUI transport are preserved byte-for-byte. Models, stats, names, recipes, permissions, world data and backend callbacks are unchanged.

## Reproduction and acceptance

Use Python 3.12 and network/resource-pack/central/generator/requirements.txt for generation:

```
python tools/generate-vanilla-dune-art.py --client /path/to/official-26.3-client.jar
python tools/preview-vanilla-dune-art.py --client /path/to/official-26.3-client.jar --output /path/to/previews
python tools/test_plugin_vanilla_art.py -v
```

The generator rejects an unpinned client. Production assembly and validation use only the Python standard library. material-manifest.json records paths, dimensions, families and hashes. Coverage validation traverses 1,658 item definitions and 2,344 model references, including 64 native generated trim sprites. PNG CRCs, alpha/UV masks, animation metadata and protected custom assets are checked.

Initial image-tool stone/wood concepts in concepts/ are design references, not automatically packaged textures. Prompts and hashes are recorded separately. No AI API key is required to reproduce the procedural output.

The central builder applies this artwork before the unchanged custom layers. Delivery remains one pack for all servers. The live baseline is a3dee6d / GUI 1.1.35. This candidate requires exact-head canonical CI, artifact/hash review, pack-only guarded publication and a connected-client canary. All installed runtime JAR bytes must remain unchanged. Offline contact sheets are not in-game proof.
