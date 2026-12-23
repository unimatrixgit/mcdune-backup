# Java 26.3 artwork and planet-layer repair

This release corrects delivery and render references, not game mechanics.
Java 26.3 uses resource-pack format 97.1. The published network v3 and
materials v2 / Arrakis v4 archives advertised a maximum of 97.0. In addition,
the GUI plugin offered the network artwork exclusively in the Guild lobby;
planet material packs use a distinct UUID and do not contain equipment models.
Arrakis v4 includes the original jerboa PNG and item-display geometry, but the
entity sprite is not in either vanilla model atlas and the models omit particle
references.

The repair builds two immutable network packs from the exact, SHA-256-pinned
v3 archive. The world pack retains the existing custom namespace, item models,
spice carrier, fonts, and GUI artwork; lobby-only sand and vanilla entity
overrides are excluded. The lobby variant preserves every v3 asset as-is.
Every material pack retains its existing block/item pixels. Arrakis v5 only
adds the sprite to both model atlases, fixes particle aliases, and corrects
metadata; all five fauna models retain their exact element geometry, face UVs
and original jerboa PNG. No equipment definitions are repainted.

## Rebuild and test

Download the two immutable input archives from the existing public downloads:
`DuneRealms-Network-Artwork-v3.zip` and
`DuneRealms-Materials-arrakis-v4.zip`. The seven other profile inputs are
checked-in material v2 archives. From the repository root:

```sh
python3 tools/build-resourcepack-repair.py INPUT/DuneRealms-Network-Artwork-v3.zip INPUT/DuneRealms-Materials-arrakis-v4.zip OUTPUT
DUNE_REPAIR_BASELINE_DIR=INPUT python3 tools/test_resourcepack_repair.py -v
gradle --no-daemon -p DuneRealmsGUI test jar
```

Optional `DUNE_REPAIR_CLIENT_JAR` points to a local Java 26.3 client JAR,
enabling validation of all custom item/model references against actual vanilla
files. Stored ZIP entries, fixed order and timestamps make the archive hashes
independent of the compressor implementation. The checked-in manifest is the
source of the immutable URL and hash pins. The new resourcepack CI performs
the same baseline check and builds an artifact after the approved merge.

## Publication (only after approval)

1. Verify all artifact SHA-1 and SHA-256 values against this manifest. Publish
   every archive at its new URL, never overwrite a previous immutable download.
   Verify each public URL returns the entire exact pinned archive before changing
   plugin/configuration.
2. Confirm the active lobby and five planet backend locations from the current
   proxy inventory. Confirm installed GUI plugin versions, existing material
   aliases, pack pins, and previously configured pack IDs; backup each actual
   target file. Preserve existing gameplay plugins and unrelated settings.
3. Deploy the tested GUI plugin on each Java backend. Keep the world and lobby
   artwork configurations separate; the new bundled defaults upgrade the
   known old network configuration, while exact old material pins upgrade
   without changing enabled flags or custom aliases. If the lobby sends the
   base pack during vanilla configuration, change its `server.properties`
   network URL and SHA-1 to the **lobby** manifest pin with the same network UUID
   to avoid an old/new double offer. Do not configure the planet pack as the
   global network pack. Bedrock and the lobby's native MCGUI renderer are unchanged.
4. Verify real 26.3 Java joins and proxy transfers: Guild → Arrakis → Kaladam →
   Giedermark → Kaiterhof → Sigmadraken IV → Guild; also the two configured
   dimension profiles. Client logs must show the network pack UUID and the
   current material UUID, both loaded with no missing jerboa sprite/particle
   warnings. Inspect live jerboa standing/walking/curled geometry, tiny worm,
   equipment icons, correct spice tools and compressed spice, walls and distinct
   planet textures. No manual legacy DuneResourcePack.zip should be required.
   Verify the Bedrock fallback and existing native lobby menus.

Do not claim a live repair from the archive tests alone. Before owner-approved
publication, the new immutable URLs are intentionally unpublished.
