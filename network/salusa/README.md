# Salusa Secundus

This separate Normal world runs on Kaitain. It leaves Kaitain's primary world and difficulty intact. Multiverse-Core 5.8.2 and Multiverse-NetherPortals 5.1.0 provide the world registry and bidirectional Nether-portal route.

Salusa is the former Corrino homeworld and Imperial prison planet. The 2021 shooting script describes stony ground and strong winds; the books establish extreme hardship rather than one exact Minecraft biome list. This implementation interprets that setting as wind-scoured gravel hills, jagged and stony mountains, snow slopes, badlands and arid basins, with Deep Dark and dripstone caves below. Native hostile pools apply to each biome. Villagers and wandering traders are rejected, and vanilla structures are disabled, so villages cannot generate.

References: [Dune shooting script](https://d2bu9v0mnky9ur.cloudfront.net/academy2021/scripts/duneMxFtT98NYwBsMltl20211109/dune_final_shooting_script_6_19_20.pdf), [Salusa Secundus reference](https://dune.fandom.com/wiki/Salusa_Secundus), [Multiverse world properties](https://mvplugins.org/core/fundamentals/world-properties/), [portal links](https://mvplugins.org/netherportals/fundamentals/commands-usage/).

The requested alternate worm ecology uses its own relocated controller, persistent entities and marked Light Spice deposits. Original Kaitain worm classes and inventory/profile persistence remain intact. Light Spice is a separate Yellow Dye item with producer/origin markers. It cannot be counted as Arrakis Melange or credited as an Arrakis harvest. The central P&O sale channel pays 25% of current Guild gross, rounded down once at the total, with the existing Trust levy and idempotent native inventory checkpoint.

Create the world with `mv create salusa_secundus normal --generator DuneTerrain:salusa_secundus`. Set its difficulty through `mv modify salusa_secundus set difficulty hard`, not the vanilla global difficulty command. Enable its native monster spawning, clear only its monster exception list, and link `mvnp link nether kaitain salusa_secundus --bidirectional`. Grant ordinary players access to these two exact worlds only. Preserve existing worlds and portal data.

`salusacycle start [x z]` is console-only, requires loaded unclaimed sand, and queues one genuine initial brood. `salusacycle status` reports completion and persists the outcome in the world's PDC. It does not force chunk loads or grant inventory items or money.

All installation and shared resource-pack changes use the protected proxy-join, native save and profile-lock gate. There is no world reset in this release.
