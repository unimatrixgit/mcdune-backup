# Owner item pack and official Axiom installation

This record documents deployed operations. It changes no runtime code, artwork, installer or workflow. Do not deploy an artifact generated from this documentation commit. The installed first-party runtime remains the reviewed Pillager release; the current resource pack is the accepted item-only source `0a341290b5666b9d5ad6eaddb406d401afe9b9ab`.

## Resource pack

PR21 passed automatic CI64/API1068/job1081. Artifact7995 was independently checked against its checksums and committed deployment helpers. Its public pack is [DuneRealms Resources 0a34129](https://www.dunerealms.com/downloads/DuneRealms-Resources-0a341290b5666b9d5ad6eaddb406d401afe9b9ab.zip): 21,101,881 bytes, SHA-256 `b4e5ee9a8d241dd0c71ad6dc8e614379528c3956efde4c3b1c2d495c983378ed`, SHA-1 `5ad20ab46ca10aa3c5d34f40803d0d1eb7e05f18`.

Comparing the actual ZIP with the previously deployed 02e pack found the same 3,575 entries: exactly 654 supplied vanilla item PNGs changed and all other 2,921 entries were identical, including jerboa artwork/models, the repaired items atlas, custom items, fonts, pack metadata and GUI transport. All four artifact JARs matched their previously reviewed bytes. The guarded installer selected only the byte-identical GUI adapter and changed the four resource-pack properties plus owned pack configuration. The fixed server-pack UUID remains `c24c7cf5-a292-539d-971f-a96d8b838162`.

The built publisher backed up the nginx snippet at `/etc/nginx/snippets/dunerealms-gui-download-v3.conf.before-menu-20261129T195431.467545Z`. Receipt-backed pack rollback remains available under `/opt/dunerealms/backups/owner-pack-0a34129/` on each host. Non-pack properties and every pre-existing JAR's bytes, owner and mode were checked after startup. The separate Axiom addition is explicitly recorded below.

| Server | Final observed startup, Europe/Brussels (UTC+1) |
| --- | --- |
| Lobby | 20:56:57 |
| Arrakis | 20:59:32, after the subsequent Axiom restart |
| Caladan | 20:58:35 |
| Giedi Prime | 20:58:36 |
| Kaitain | 20:58:42 |
| Sigma Draconis IV | 20:58:44 |

Actual receipt paths, pack pins and verification results are in [Lobby evidence](evidence/owner-pack-20261129/lobby-poststart.json) and [planet evidence](evidence/owner-pack-20261129/planets-poststart.json). Raw log timestamps there are UTC. Lobby had two logged errors and Kaitain had 25; those existing issues were not fixed or used to claim a clean error log. Other planets recorded zero errors in these startup logs. Connected-client visual acceptance was not performed during this operator check.

## Official Axiom component

The Owner explicitly requested adding the JAR to Lobby and Arrakis. The operator installed the official Modrinth `93qRRLuz` server component, descriptor `AxiomPaper 6.0.1+26.2`, API26.2, SHA-256 `06f38a38e068e6008663b42c031df44f83cbb4dd097f945c234a5d5d64be0018`. Vendor bytes are not committed or redistributed in first-party artifacts. Exact provenance and sanitized receipts are in the [vendor record](../ops/vendor-provenance/axiom-6.0.1-26.2.json).

Both services logged Axiom enabled and Paper ready. Existing Axiom configuration was backed up and remained byte-identical, SHA-256 `acca86fe25866bb3c2cec759dba4395f246dd52c058245b371881862d91ab468`. No OP or permission grants, version bypasses, claim changes or world edits were performed. Server startup is not a claim that client editing, licensing or client/server protocol conversion has been tested.

Private vendor-install receipts are `/opt/dunerealms/backups/lobby-axiom-20261129/20261129T194932Z/receipt.json` and `/opt/dunerealms/backups/arrakis-axiom-20261129/20261129T195907Z/receipt.json`. Axiom rollback would stop only the corresponding service, verify and remove only this newly installed pinned JAR, preserve the existing configuration directory and other plugins, then restart and verify readiness. It was not exercised on the live servers.

Future first-party builds must retain this separately installed vendor component. The subsequently proposed desert-block artwork is outside this deployed record; its rejected preview was not merged or deployed.
