# Final release evidence — 29 November 2026

## Source and build

Atlas fix PR17 is pinned to 67db68218c206dce239181a5b201bbc75b18a620. Canonical CI47/API1039 passed; artifact7519 contains the release. The pack is 21,105,197 bytes, 3,570 entries, SHA256 97212da292b7533d73132ecd0971271f5b15ec72e0c94984c29ad7f5a0e6009b. All four plugin binaries match the prior bcab release. The only pack-entry change from the previous artwork pack is registration of dunerealms:entity/jerboa in the item atlas. All six servers installed this release and completed startup. Post-install client appearance is not yet verified.

## Arrakis reset

The coordinator installed Terrain source78dea2fb774f1fa2924ea9c6e17c894a150fd870 through the built reset helper after verifying a complete private world snapshot. Only Arrakis overworld region/entities/poi were regenerated. Eight player files, other plugin binaries and metadata, configuration, and world generation/Paper identity metadata were preserved. No other world was reset.

Five saved terrain columns across a 128-chunk scan showed four regular sand blocks over three sandstone blocks. Paper reached startup completion. On Paper26.2 the preserved seed settings are in dimensions/minecraft/overworld/data/minecraft/world_gen_settings.dat; Paper identity metadata is in dimensions/minecraft/overworld/data/paper/metadata.dat. Do not describe these as level.dat seed fields.

One BrushableBlockEntity/AIR warning was newly observed during generated chunk loading, compared with zero in six reviewed prior logs. Existing populator interaction is a hypothesis, not an established cause. Six no-safe-quest-NPC-spawn warnings per prior log were verified pre-existing. No repeated fatal/startup failure was established.

## Rihla and website boundaries

The coordinator restored the original CMS publisher through web484f121 and configured Rihla through web0097a85. The Rihla setup created an audited zero-opening-balance backing account and enabled three persisted settings. A read-only cash_recent_deposit request returned200/ok with no voucher. This proves service availability, not a cash withdrawal or deposit.

At the owner's request, six Exchange listings were removed after private stock/key archival. Stock was archived, not returned to inventories. Paid-delivery records and balances were untouched. Official CMS sales target the existing in-game treasury; ordinary player resales retain player settlement.

## Final fleet verification and acceptance limits

Chat sourcebcab was installed on lobby and reached startup completion. Only DuneMenus changed in that installation. No Minecraft game window was available during the operator check; no connected-client chat or financial action was performed by the agent. Local renderer checks used the pinned private MCGUI runtime; they are not an enforced CI renderer check.

Source67db was merged and artifact7519 was independently checked before deployment. Every one of the other3,569 ZIP entries was byte-identical to the prior pack. All six installer helpers were unchanged. The immutable publication used the built publisher; nginx backup: `/etc/nginx/snippets/dunerealms-gui-download-v3.conf.before-menu-20261129T132842.960693Z`. The resulting snippet hash was `45acdd77d0d872bbe1b048b4044017b9857ad29e4647c76fea2738cbc452679b`.

| Server | Paper startup completion (Europe/Brussels, UTC+1) | Changed runtime JARs versus its previous installation |
| --- | --- | --- |
| Lobby | 14:33:09 | None; already on the same frontend bytes |
| Arrakis | 14:35:06 | DuneMenus and DunerealmsGUI |
| Caladan | 14:35:49 | DuneMenus and DunerealmsGUI |
| Giedi Prime | 14:35:47 | DuneMenus and DunerealmsGUI |
| Kaitain | 14:35:54 | DuneMenus and DunerealmsGUI |
| Sigma Draconis IV | 14:35:55 | DuneMenus and DunerealmsGUI |

All six now run DuneMenus2.0.6 and DunerealmsGUI1.1.39 with the exact pack hash above. Non-pack server properties were semantically preserved; Paper may rewrite comments/timestamps, so full-file byte equality is not claimed. Every other JAR hash and owner/mode was preserved, including Arrakis Terrainb0777941e5c320e16731e447101b4157fb8af917951fc0e3128c4e6b73710b4f. Lobby retained two known JARVIS food/brewing errors and Kaitain25 known Typewriter errors; the other four startup captures had no errors. These counts are not a claim that every gameplay action was tested.

Raw log times in the JSON evidence remain UTC. Exact receipts and sanitized verification are in [the evidence directory](evidence/final-release-20261129/). These are operator-produced count/hash/status records, not full private world receipts or player-file maps. No financial transactions were run by the agent. Final client visual, chat, deposit and withdrawal acceptance remain unobserved while the owner is away.

This follow-up changes CI policy and evidence only. Do not deploy its artifact. Verify the real branch-push status before enabling the proposed main protection. Back up the exact finished source/deployed manifest before opening Beta1.0.2.0 — The Pillager Update.


## Earlier canaries and operational recovery

Earlier313/6807/7a/146/bcab installations were limited canaries and were not equivalent to this final fleet state. The final release retains the focused Rihla pages, actual operation button above denomination choices, chat RIA input, native service callbacks and pending-purchase identity.

Before the earlier PR11 merge, the coordinator diagnosed a latched Forgejo LevelDB ENOSPC error after confirming free space and service-user write/fsync. Only Forgejo was gracefully stopped/restarted; the queue was privately archived, not deleted. Recovery archive SHA256: a1821abd5b493316b6963ebcf04aeb96abe7b6531bea83e2139cc7177964ff1d. No manual Git merge bypass or game-host change was part of that recovery.
