# Arrakis inhabited villages and buried archaeology

This release is scoped to the existing Arrakis Core and Terrain variants. Compile only Core and Terrain. There is no shared resource-pack change and no proxy restart required.

- The existing sandstone village generator now has a 4096-block minimum spacing, retaining its terrain-suitability checks. Four real desert villagers inhabit each successful village, with native beds, job sites and persistent population provenance. These villagers survive the existing Arrakis ecology filter. The independent abandoned settlement remains empty.
- Successful abandoned settlements beside Harkonnen forts contain a native Trail Ruins tower and two native building pieces below their cistern. These are archaeological Trail Ruins, not Trial Chambers. Suspicious gravel uses the original common and rare archaeology loot tables.
- Sandtrout use the adult worm's exact head, teeth, palette and body-ring model at 6% scale; Little Makers use 12%. The native carriers are invisible. Models are rebuilt after load and removed on death/unload. Only marked makers are affected. Life timing, 20% survival and eight-Melange byproducts remain unchanged.

## Explicit world-reset scope

The owner requested regeneration of the Arrakis overworld and then expressly required Sietch Tabr to remain. Preserve current native region, entity and POI records for Tabr's exact pasted build plus three chunks of surroundings. The original schematic is a geometric reference, not a replacement for the live build and its contents.

The reference was pasted at (792,69,1480), size 88x60x72, offset (-44,-7,-66). Its block bounds are x748..835, y62..121, z1414..1485. The preservation helper copies only the selected chunks into new region containers, keeps each selected compressed payload and timestamp exact, and excludes all other old chunks. Preserve quest-position/Citizens records, world identity/seed and player/account/inventory files.

Close new proxy joins and Arrakis backend joins, cleanly save/kick remaining Arrakis players and prove selected native session/connection locks released before replacement. Other backend and proxy JVM invocations must remain unchanged. After the scoped source-pinned JAR installation and regeneration, require native startup, current Tabr floor/structure/contact checks, existing food/hydration/menu readiness, saved world files and correct fire rules before reopening access. Diagnostic failures hold for inspection; no automatic fleet rollback.
