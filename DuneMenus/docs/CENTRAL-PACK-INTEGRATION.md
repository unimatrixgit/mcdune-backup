# One central DuneRealms resource pack

## Owner request and bounded execution brief

Replace the old per-world pack structure with one Dune-themed pack on all six backends. Integrate the two owner-provided archives and their full accompanying report; preserve card-art atlases and the working GUI/JARVIS backend. The supplied assets supersede the paused Xeindom/XAE experiment. No Xeindom input is used by this build.

Inputs: DuneRealms-Pack-Source.zip SHA256 `6e04997793324acd48946ea39e0fc08c4b03cce8c71bceb1fbe5d5d4c7d5e0cd`; DuneRealms-Central-Pack.zip SHA256 `01be079ac91687710a94993e5cf9742506f54ef8bc933f3f799340bcc1be0806`. Archive README/report instructions were reviewed as integration context, not executed blindly. The incoming pack is an overlay, not a standalone replacement. Its claimed reference validation is independently checked after complete assembly.

Source is under `network/resource-pack/central/`: original procedural generator (ported only to repository-owned input/font paths), owner-supplied overlay artwork, and necessary existing custom DuneRealms assets. Existing shared card fonts/atlases and the pinned MCGUI transport are included by the builder. Untouched vanilla blocks keep vanilla assets; this is not a claim that all vanilla terrain textures were redrawn. The original per-world vanilla material overrides are not carried forward.

Steps: validate/pin inputs; assemble deterministic complete ZIP; validate model parents/textures/items/fonts/atlases against the actual official26.3 client; add cosmetic item-model hooks; bind GUI readiness to the server-owned pack UUID; test deployment and rollback; build through canonical CI; publish immutable bytes; canary and then verify all six. No backend schema, payment, item-stat or world-generation changes.

## Build and visual boundaries

`tools/build-unified-resourcepack.py --source EXACT_SHA --output DuneRealms-Resources-EXACT_SHA.zip` builds from checked-in art. Its validation client is the official26.3 JAR pinned in inputs.lock.json (downloaded into build cache, never redistributed). Metadata supports formats88–97 (26.2–26.3), with the vendor's original versioned transport entries preserved; the overlay's unverified46–99 declaration is replaced.

The complete pack retains existing card-art glyphs and food/entity assets, including the exact owner-observed `dunerealms:ecology/jerboa_cooked_meat` and `dunerealms:equipment/uncommon_mk3_{helmet,chestplate,leggings,boots}` keys. Tests cover all224 quality/equipment variants and the complete model/font graph. No minecraft:default font override is included. The historical dangling dunerealms:imperial_menus reference has a real compatible font definition; a negative regression fixture reproduces the fatal missing-font condition and fails validation.

The GUI adapter type-checks legacy native ID, quality and MK tags before reading them; STRING and INTEGER marks are supported without invalid primitive casts. It changes only the item_model component from existing native IDs or valid existing quality/mark metadata. It does not generate grades, change native identity, item type/amount, damage, lore, enchantments, attributes or bank state. Unknown foreign/refit/food models remain untouched. Known obsolete per-world visual components are cleared while retaining their original materials and provenance. Relevant join, inventory, held-item, pickup and drop paths receive presentation hooks; newly stamped authoritative metadata is read on the server thread.

The owner acknowledges that every dried kelp block uses the spice carrier texture network-wide, including crafted blocks/lobby. Suspicious sand stages also change globally. Worn armour skins and entity redesign are outside the supplied overlay; existing required custom entity artwork is retained. Bedrock/Geyser conversion is not claimed.

## One-file delivery and rollback

Use one permanent URL `https://www.dunerealms.com/downloads/DuneRealms-Resources-EXACT_SHA.zip`, exact built SHA1/SHA256 and UUID `c24c7cf5-a292-539d-971f-a96d8b838162` on every backend. GUI menu-pack.yml uses delivery: server and the same UUID. It observes SUCCESSFULLY_LOADED for that UUID and never offers a second GUI pack. MCGUI remains external merged mode, public-url empty, telemetry disabled; the pinned runtime's merged hasPack behavior is guarded by the GUI's actual successful-load state.

The built immutable publisher retains old download routes for rollback. The explicit fleet installer retains the gui-preserve-backends guard. For this rollout select ONLY DunerealmsGUI.jar (version1.1.34); keep installed DuneMenus/NPC/Lobby/MCGUI and all backend JARs. Before applying, the coordinator independently verifies actual inventory and a published pack hash. Use the selected built tools and manifest together.

Receipt format3 additionally backs up server.properties bytes/UID/GID/mode and changes ONLY resource-pack, resource-pack-sha1, resource-pack-id and require-resource-pack. Plans/receipts contain no other property values. Other fields are checked by canonical semantic hashes; Paper-generated timestamp comments are not treated as configuration drift. Explicit application-level rollback restores original JAR/configuration/properties bytes and metadata, and refuses unknown subsequent setting changes. Auto rollback restores the same state after a failed start. No direct SSH implementation is embedded; the authorised coordinating chat performs host invocation.

## Validation and acceptance

Required: canonical source build/tests; deterministic complete ZIP; all model/font/item/atlas references close against real client assets; duplicate atlas sprites and missing-font regressions fail; all224 equipment mappings resolve; final ZIP hashed after full assembly; public bytes equal CI; same URL/hash/UUID on all six; retained backend bytes/metadata unchanged; actual Minecraft client accepts the pack without default-font failure and displays food, equipment, currency, dropped items and blocks correctly; GUI and NPC actions remain functional. Server startup alone is not visual acceptance.

Generator source is retained with pinned numpy/Pillow requirements and bundled OFL Poppins font; canonical releases package reviewed committed artwork instead of silently regenerating images with different library versions. Regeneration is an explicit review step into a fresh output directory. Input archive hashes, font source/license and legacy-art provenance are in inputs.lock.json. No paid product or vendor plugin JAR is added.

Until an exact-source rollout is independently verified, this document describes source readiness and acceptance criteria, not a delivered or client-tested result. The separate spice-banking investigation is not changed by this pack integration.
