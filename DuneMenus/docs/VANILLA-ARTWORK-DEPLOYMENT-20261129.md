# Vanilla artwork deployment — 29 November 2026

## Objective and boundary

Record the verified delivery of the owner-approved familiar-shape Dune materials, with the stronger Dune II-inspired ore and metal treatment. This change records evidence only. Do not deploy artifacts built from this documentation commit.

The installed artwork source is `79326a2531774dbf57383e4fed1e447dd52b4066` (PR9, canonical CI24/API1012/job1025, artifact6990). Runtime binaries remain identical to a3/GUI1.1.35. The existing guarded installer requires its matching GUI selection, so it reinstalled the exact same GUI bytes while updating the pack properties and owned configuration. No backend binary, economy, permission, world-generation or raider change was installed.

## Exact artifact and publication

- Downloaded wrapper: 44,270,634 bytes; SHA256 `a88a8f19ed25a77504c4dd7a08a0fb995707f69e69bdfbc86ab7db8084296f9d`.
- All 19 checksum targets passed. All four release JARs and six deployment helpers matched the previous a3 artifact byte for byte.
- Pack: `DuneRealms-Resources-79326a2531774dbf57383e4fed1e447dd52b4066.zip`; 21,105,132 bytes, 3,570 entries.
- SHA1 `77e78780bcdb14c962c70fc9a3501c35df8bb80a`; SHA256 `61931cc463933706fb391ce8aaff78138ff1377241e062aac000aa144242a10d`.
- Existing shared server-owned UUID: `c24c7cf5-a292-539d-971f-a96d8b838162`.
- Immutable public URL: https://www.dunerealms.com/downloads/DuneRealms-Resources-79326a2531774dbf57383e4fed1e447dd52b4066.zip . The built publisher and each read-only installation plan verified the public bytes against the manifest.
- Built publisher ran under the shared promotion lock, validated nginx and retained the snippet backup `/etc/nginx/snippets/dunerealms-gui-download-v3.conf.before-menu-20261129T095935.714648Z`.

The final source contains 2,289 artwork PNGs, preserving seven protected spice textures, ordinary silhouettes, native trim templates and existing custom/card/transport assets. Only the declared metal icons and ores receive the stronger futuristic redesign. No broad entity, vehicle or worn-armour reskin is included. Independent coordinator checks passed all 12 artwork and six complete-pack/dependency tests; canonical CI also tested and built the eight plugin modules and rollout checks.

## Installation and rollback evidence

Every verified service was stopped before installation, backed up through the built receipt3 installer and restarted. All six reached Paper startup completion with GUI1.1.35 enabled. Before/after snapshots show **zero changes to every installed JAR's hash, UID, GID and mode**, and preservation of all non-pack semantic server properties. Paper's generated comment timestamp is not claimed byte-identical.

Receipts under `/opt/dunerealms/backups/vanilla-79326a/`:

| Server | Receipt |
| --- | --- |
| lobby | `20261129T100042.351627Z/lobby/receipt.json` |
| arrakis | `20261129T100453.757119Z/arrakis/receipt.json` |
| caladan | `20261129T100556.307189Z/caladan/receipt.json` |
| giedi_prime | `20261129T100556.307189Z/giedi_prime/receipt.json` |
| kaitain | `20261129T100556.307189Z/kaitain/receipt.json` |
| sigma_draconis_iv | `20261129T100556.307189Z/sigma_draconis_iv/receipt.json` |

The previous a3 immutable pack, configuration backups and receipt rollback tooling remain available. No rollback of this release was required. See [the sanitized evidence](evidence/vanilla-79326a/vanilla-79326a-summary.json) and [the receipt3 contract](FLEET-INSTALL.md).

## Connected-client acceptance and limits

The lobby recorded the central pack UUID loaded at 10:03:28 UTC (11:03:28 Europe/Brussels). After reconnecting, the owner explicitly answered **“Artwork and menu work.”** The screenshot and later feedback also confirm the menu remains responsive. This is one connected-client lobby acceptance, not proof of every asset, callback or world.

Arrakis, Caladan, Giedi Prime and Sigma startup captures contained no ERROR lines. Lobby retained the two known JARVIS food/brewing ServerLoad failures. Kaitain's 25 Typewriter missing-entry signatures matched the previous a3 startup exactly; those issues were not repaired or introduced by this artwork release.

Subsequent owner reports identified separate GUI work: role labels and text clipping, spacing, the website logo and richer icons/item cards, and a difference between `/exchange` and the working GUI Exchange route. These remain separate implementation/acceptance tasks; this report does not claim them fixed. The owner accepted this GUI foundation and its speed. The supplied Claude raider ZIP is the final base design, with implementation/testing owned by the plugin agent; no raider source or gameplay change was part of this release.
