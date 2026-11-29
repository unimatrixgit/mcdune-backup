# Build-owned stacked menu delivery

The existing MCGUI0.8.6 runtime calls Player.addResourcePack with UUID.nameUUIDFromBytes("uiengine:pack"). It stacks its pack rather than clearing the server world pack. In mode external with blank public-url, offers() is false and mergedElsewhere() is true. Its has(player) method can assume readiness in that mode; our sender therefore additionally requires an actual SUCCESSFULLY_LOADED event for the exact MCGUI pack ID before opening any new menu or enabling item-card assets.

The canonical build preserves all116 entries from the pinned generated MCGUI client transport and adds exactly75 approved assets/dunerealms entries, including389 card mappings. It excludes every old baseline/world-artwork entry and all vanilla block/entity replacements. The client pack explicitly includes26.2 shaders/formats88–96. The private vendor plugin JAR is not in public source or CI artifacts.

DunerealmsGUI no longer starts legacy PlanetTexturePacks/EcologyArtwork delivery and no longer offers NetworkArtwork-v6. It offers only the separately stacked built menu overlay. Server-owned per-world resource-pack settings and bytes remain untouched. The MCGUI runtime is configured external/blank URL with telemetry, update-check and web imports disabled; no vendor upload or built-in pack server is used.

Publish through the CI-shipped publish-plugin-menu.py, first read-only, then --apply, supplying --artifacts, --expected-source, --store and --snippet. The verified web hosting contract is host91.107.196.242, store /var/lib/dunerealms-public-downloads, included snippet /etc/nginx/snippets/dunerealms-gui-download-v3.conf. The built publisher copies only DuneRealms-Menu-<source>.zip, refuses conflicting immutable bytes, preserves all existing routes, backs up the snippet, appends one exact idempotent location, runs nginx -t before reload, and restores config on test/reload failure. The permanent URL is https://www.dunerealms.com/downloads/DuneRealms-Menu-<source>.zip. Never use an expiring artifact link as client configuration.

The built fleet installer requires inventory menuPack.url equal to that permanent URL. It verifies the actual public bytes against the CI menu ZIP/manifest before stopping anything. For selected DuneMenus targets it writes only owned MCGUI/config.yml and DunerealmsGUI/menu-pack.yml, records/writes their hashes, backs up existing owned config bytes, and restores them together with JARs on failure. Unexpected unmanaged config is refused. New data directories and JAR/config files inherit plugin-directory ownership so root-staged0600 runtime bytes can be read/run by the game service without changing the private source file. No server.properties write exists in either tool.

## Verified staging fact — not installation

The authorised coordinator staged the existing reviewed MCGUI runtime privately on both verified game hosts at /opt/dunerealms/rollouts/private/MCGUI-0.8.6-69a454291cc27c36cdbc680bfbde245a90a3913de53cc1591c502a5a49124300.jar, root-owned0600. SHA25669a454291cc27c36cdbc680bfbde245a90a3913de53cc1591c502a5a49124300 was rechecked after transfer. That was prerequisite staging only: no plugin installation, service restart or GUI delivery was performed at that point. No credential/key path is part of this handover.

Current fleet Paper is26.2-135/API26.2.build.135, not the historical compile API1.21.8. Existing isolated logs establish MCGUI0.8.6 startup on matchingPaper. Actual new renderer checks cover15 menu families/152 action hitboxes; connected-client transport, NPC interactions and current world textures still require rollout checks. Citizens is absent and its compatible runtime remains pending official vendor access; do not claim Citizens conversion complete.

Inventory extension:
```json
"menuPack": {"url": "https://www.dunerealms.com/downloads/DuneRealms-Menu-<exact40hexsource>.zip"}
```
Replace the placeholder with the actual built source. The coordinator retains exclusive host invocation; all persistent code/config publication goes through these committed build tools.
