# Arrakis terrain: bounded generation and reset

## Owner scope and verified target

The owner explicitly requested a full Arrakis world reset after specifying four regular sand blocks above three sandstone blocks, no red-sand filler, generation-only spice blooms as rare as vanilla desert wells, and fewer new camels. The reset targets only `/opt/dunerealms/servers/arrakis`, `dune-arrakis.service`, level name `arrakis`. Lobby and the other planet servers are excluded. Preserve player identity, inventories, statistics, advancements, central keys, claims, economy and earned progression. The owner's later world-reset instruction supersedes preserving the old Arrakis terrain/builds/containers; the old world remains privately recoverable.

The actual installed filename was `DuneTerrain-1.0.7.jar`, but its descriptor is **1.0.12-arrakeen1-fauna4-trails1-surface1-fauna606**, SHA-256 `012f9b0055020a94de955ec277cc46ca82a5efc8149e748ff30a333b6bc026dc`. Do not infer versions from filenames. Actual Bukkit mapping is `worlds.arrakis.generator: DuneTerrain:arrakis` with the matching biome provider. Actual Paper is 26.2 build 135; no Paper upgrade is included.

## Source changes

- Ordinary dune columns are SAND at surface depths 0–3, SANDSTONE at depths 4–6, then STONE/bedrock below. Heights, seed and formation settings are unchanged. Existing retained `filler: RED_SAND` configuration cannot silently override these Arrakis layers. Other planet generation keeps its existing path.
- Authentic DRIED_KELP_BLOCK spice disks previously depended on red sand below the surface. Their predicate now recognizes the new layer profile and places them below the four sand layers. Existing harvesting/identity/value rules are retained.
- New bloom anchors use a deterministic seed/chunk-bound algorithm with one-in-1000 chunk attempts and the existing sand/height checks. The target runtime's actual `data/minecraft/worldgen/placed_feature/desert_well.json` uses `rarity_filter` chance 1000, in-square placement, MOTION_BLOCKING heightmap and biome checks. This matches attempt rarity, not a guarantee of one successful bloom per 1000 chunks.
- Keep `spice-blow.spacing=2000` for historical anchor proof. Add `spice-blow.rarity=1000` for the new algorithm. Both old and new valid anchors remain accepted by the existing discovery proof. Reuse magma markers, detonation, authenticated spice drops and announcement/proof callbacks. No timed regeneration or reward change.
- New unprotected natural/chunk-generation camel allowance changes from the verified 50% to 10% on Arrakis: 80% fewer accepted attempts. This spawn policy does not kill existing or protected/tamed/named/NPC/custom/bred camels and does not affect other worlds. The separately authorised world reset archives old entities along with the old terrain.

## Retained runtime compatibility

The candidate retains all 28 old Terrain classes and their public fields/methods, verified without invoking gameplay. Pin the unchanged starter-repair resource. Read-only local comparison found StarterRepairDrops, FaunaProof and ChukkaMobs byte-identical to the actual retained runtime; normalized FaunaModels bytecode is identical, and JerboaMobs differs only in synthetic lambda numbering. Existing four starter repair parts, 5% player-kill drops, spice crafting and fauna/proof tests remain part of the build. No Core, Essentials or JARVIS JAR is shipped or replaced.

Candidate descriptor: **DuneTerrain 1.0.14-arrakis2**. The dedicated `arrakis-terrain.yml` workflow tests/packages Terrain only. The general GUI installer deliberately refuses Terrain replacement and must not be repurposed for this operation.

## Exact Paper 26.2 reset boundary

Verified layout is `arrakis/{data,dimensions,players,datapacks,level.dat,level.dat_old,session.lock}`. Player storage is `players/{data,stats,advancements}`. There is no root `uid.dat` or old root `region` folder. The only actual dimension is `dimensions/minecraft/overworld`, containing `data`, `region`, `entities`, `poi` and its `paper-world.yml`.

The built helper makes a complete private, hash-verified world snapshot while the exact service is stopped. It then archives **only** the overworld `region`, `entities` and `poi` directories and installs the single source-pinned Terrain JAR into the original installed filename. It leaves all other world files byte-for-byte untouched before restart, including player files, root/dimension persistent data, `level.dat`, datapacks and dimension settings. On the verified Paper26.2 runtime, seed settings are stored in `dimensions/minecraft/overworld/data/minecraft/world_gen_settings.dat` and Paper identity metadata in `dimensions/minecraft/overworld/data/paper/metadata.dat`; both were retained with the dimension data. It never runs SQL or changes central identities/claims/economy. Retaining identity also preserves coordinate-based historical proof and personal-loot keys. Paper may normally rewrite metadata after restart; do not claim whole-world byte equality after the game resumes.

Original JAR mode/owner are preserved. All other JAR hashes/owners/modes and configurations are checked. Paper's generated `server.properties` comment timestamp is ignored when checking its actual settings. No recursive delete occurs. Old chunk directories and a complete snapshot remain in a root-private backup. Receipt rollback restores old chunk directories/Terrain while retaining **current** player/world metadata, and archives any newly generated chunk directories rather than deleting them.

## Operator commands and acceptance

Run only through the coordinating operator on the verified host, using the exact reviewed CI artifact and full source SHA. Existing reset authority does not authorise another root or world.

```sh
python3 reset-arrakis-terrain.py --root /opt/dunerealms/servers/arrakis --artifacts /exact/verified/artifact --expected-source FULL_SOURCE_SHA
# After reviewing that exact plan:
python3 reset-arrakis-terrain.py --root /opt/dunerealms/servers/arrakis --artifacts /exact/verified/artifact --expected-source FULL_SOURCE_SHA --apply-reset
# If runtime acceptance fails, use the actual emitted private receipt:
python3 reset-arrakis-terrain.py --root /opt/dunerealms/servers/arrakis --expected-source FULL_SOURCE_SHA --rollback-receipt /actual/private/receipt.json
```

Apply requires the Linux administrator and an exclusive operation lock. Source/hash/identity, unit working directory, level name, generator mapping, reviewed old Terrain hash and retained data guards fail closed. Automatic restoration covers an installation/service-start failure. A successful systemd start is reported as **awaiting Paper readiness and generator acceptance**, not a working-world claim. The operator must verify Done, expected plugin version/hash, registered repair/fauna consumers, actual column layers, rarity/proof fixtures and retained players/identity after startup. No real payments or gameplay rewards are needed as tests.
