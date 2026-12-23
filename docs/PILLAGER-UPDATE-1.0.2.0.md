# Beta 1.0.2.0 — The Pillager Update

Source implementation for paired plugin/central review. This document is not deployment or live-payment evidence. No agent starts a paid raid or runs a real financial transaction as a test.

## Completed-release recovery baseline

Before this feature, the coordinator copied all DuneGit history to [serverplugins](https://github.com/unimatrixgit/serverplugins) at main`3485eec4a16a7cb5e9c638843de468050ec8af28` and [duneweb](https://github.com/unimatrixgit/duneweb) at main`0097a856f7c3f006ac7dc7c8fb14bb146c75cfaf`. All19 plugin and11 website branches matched, both fresh full-history clones passed `git fsck --full`, and the old backup/Claude branch remained unchanged. Private runtime/configuration/database backups remain private.

## Imperial raid

- `/clanraid order <clan> [--account <ID>]` uses the existing authenticated JARVIS bridge. A unique eligible clan account can be selected automatically; multiple accounts require the explicit selector. It never falls back to personal funds. `/clanraid pending` checks the original request; `/clanraid cancel-order` can close only an authoritatively confirmed unpaid intent. Staff `/clanraid cancel` stops local parties with neutral results.
- Context and preparation are unpaid. After native current-home/world/protection/safe-party preflight, central authority rechecks clan deeds, bank debit rights, the quote and home revision before posting the existing bank ledger and accepted JARVIS receipt atomically. Native warning/spawn consumes only that accepted receipt. There is no free production order command.
- Initial fee25,000DM; consecutive retaliations30,000/35,000/40,000DM. The original Tax treasury receives the fee. Cooldowns and retaliation authority are central. Native advisory design-rule tests do not grant payment or permission.
- Ten-minute warning; fifteen actual minutes after a complete party and commander spawn. Base4 plus1 per defender, capped14, with the existing minimum-defender default0. No forced world/chunk loading. Insufficient safe spawn positions or failed commander/party spawn is neutral, never victory for an empty party.
- Only players may be targeted; the ordering clan, creative and spectator players are excluded. No terrain destruction. A commander defeat ends the party after a20-second retreat. Actual deaths drop25 authentic raw spice per regular raider or1000 total for the commander, replacing the supplied gold/scrap. Retreat/despawn/restart cleanup grants no loot.
- Central quest resolution awards1000 Reputation XP for surviving the full duration,100 for commander defeat, zero Personal XP and no currency reward. Cancellation, interruption, spawn failure and rejection are neutral. Existing quest authority owns deduplication and rewards.
- Third-retaliation war work waits for an actual matched STARTED acknowledgement. Central automates the original war flow using NOW and actual clan rosters; ordinary wars keep their existing flow. Native emits evidence, not a second war engine. The authenticated root `raidEscalation` marker must contain valid order/chain/receipt-key UUIDs to permit up to5000 complete members per team; the ordinary86 projection guard remains unchanged, with no silent truncation.
- Neutral service failures queue recovery of the original fee centrally. Native never refunds/mints. If the original war campaign is already durably launched, central may return `refundState:not_due`/`war_started`; it does not undo an active war. See the paired website contract for exact financial policy.

## Durable native delivery

The pending prepare request and exact accept payload are persisted before network requests. Uncertain retries keep the same request/event IDs, input hash, nonce and original preflight timestamp. Only a matched definitive unpaid response can clear that intent; generic errors, success text or a timeout cannot.

The native journal is written atomically with forced file data before execution. It records the immutable accepted receipt, warning/start timestamps, spawned unit identities, once-only death claims and terminal delivery. Restart is neutral. A paid order predating the worker boot with no native journal is interrupted rather than unexpectedly spawned. First delivery during a running process provides a full warning even if transport was delayed. Actual start is recorded after all party members and the commander exist.

An immediate commander defeat still sends warning/start evidence before terminal outcome. One blocked record or polling failure cannot starve other durable outcomes. Acknowledgements must echo the same order/event and expected state before native delivery is cleared. A crash between persisting a death claim and creating drops can lose that drop; it cannot replay it.

## Spice-mining raiders and artwork

The supplied patch is integrated as a narrow JARVIS overlay on the existing Core spawn producer. It converts only tagged Core zombies into Sardaukar vindicators, applies the combined tagged-entity cap, and creates no independent spawn loop. Missing Terrain provenance or WorldGuard fails closed.

Only genuine newly recorded suspicious-sand raw deposits can be mined. New generation records the exact emitted coordinates; new natural bloom origins have single-use chunk provenance. Unmarked old deposits, player-placed blocks and player-built magma patterns are never retroactively blessed. Existing player harvesting remains unchanged. The separate buried DRIED_KELP_BLOCK compressed-spice disks and their value/harvest path are untouched. No Arrakis reset is part of this feature.

Raiders walk to deposits with a bounded scan budget, dig every four seconds, carry at most six raw spice and escape with that haul. Only actual carried spice drops on death. Claim regions and cancelled protection events block mining. Raw-deposit restoration uses durable owned chunk records and the existing Core respawn delay, only in loaded wilderness and only into AIR; it never overwrites a later build. Cleanup/unload does not manufacture loot.

`Goldmember's Shovel MK VIII` has its own modern item-model, gold pixel artwork and short film quotation with original Dutch-collector spice lore. Its actual material remains NETHERITE_SHOVEL to satisfy the existing spice-harvest contract; gold is its custom appearance. MKVIII and mining-tool classification use the existing eighth-mark template policy, without invented equipment stats.

The owner-supplied64×64 pillager/vindicator sheets are included. They change **all** ordinary pillagers and vindicators on clients using the pack, because vanilla entity texture replacement is global. Their final in-game UV appearance remains a client acceptance check; file parsing is not visual proof.

## Preserved GUI and release artifact

The accepted GUI Java/layout/callback source is unchanged. DuneMenus2.0.7-pillager1 embeds only the three shovel-art resources plus its version change. All73 compiled menu classes and the3223 unrelated resources are anchored to the actual deployed artifact7519. DunerealmsGUI1.1.39 must remain byte-identical. CI and the feature installer enforce these boundaries; they do not infer resource-only changes from source text.

The dedicated `Pillager Update Build` artifact packages only JarvisTranslator0.5.36-pillager1, Arrakis Terrain1.0.15-pillager1, resource-only DuneMenus and identical GUI, plus the unified pack and reviewed installer/rollback tools. It contains no Core/Ess replacement or third-party vendor JAR. The normal required branch-push plugin CI still runs all eight source modules and regression checks.

Use explicit installer mode `pillager-preserve-economy`. Lobby receives only the resource/pack pins; planets additionally receive JARVIS, and only Arrakis receives provenance Terrain. Validate both reviewed JARVIS public-ABI variants and the installed MF11.1 prerequisite, retain every Core/Ess/other JAR hash and owner/mode, and use receipt-based rollback on startup/action-readiness failure. The older GUI installer profile retains its original restrictions. Do not use the world-reset helper for this update. Rollback preserves the durable raid journals; restoring an older JAR does not itself deliver queued outcomes or refund accepted orders, which require central recovery. The reviewed WorldGuard input is descriptor7.0.19+2400-f395a16 despite its historical7.0.13 filename; installation verifies exact bytes/API, not the filename.

Paired central source/CI, exact plugin CI artifact review, compatibility and startup checks are required before rollout. Real combat, paid ordering, client art and every gameplay callback are not established by compilation/unit tests. No connected-client or live payment acceptance is claimed here.

## Installed implementation audit

Comparison with both actual retained JARVIS variants found no SQL constant changes; ExchangeInventory and77 shared existing implementations are now byte-pinned, including native OrganisationHomeNpcs. The latent Citizens home-NPC migration from older source history is excluded from this release. Remaining non-feature differences are the existing GUI plugin-name corrections; the installed accepted GUI is the target. This is stronger than public-ABI compatibility, but still requires a startup canary before activation.
