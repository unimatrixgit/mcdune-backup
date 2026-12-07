# Central pack deployment evidence — 29 November 2026

## Execution brief and result

Objective: deliver the owner-supplied custom item artwork, retained card fonts/custom assets and MCGUI transport as one complete pinned pack across all six existing backends, preserving the working backend. Correct the demonstrated configuration-phase menu readiness failure through source, review and canonical CI.

This report and guide correction are documentation only. Installed runtime remains source `a3dee6dfd8289b8c6d5c00b70b798661e96a62b9`, GUI1.1.35, from canonical CI22/API1006/job1019/artifact6915. Do not deploy artifacts built from this documentation commit.

The authorised host coordinator independently verified the delivered artifact, applied only the built publisher/installer and supplied the seven sanitised JSON evidence files in [evidence/central-a3dee6d](evidence/central-a3dee6d/central-a3dee6d-summary.json). No direct SSH was used from the plugin source chat. No quest or vanilla-artwork drafts were deployed.

## Exact tested release

- Source/PR: a3dee6dfd8289b8c6d5c00b70b798661e96a62b9, plugin PR7; verified on main and stale-open PR closed after integration.
- Canonical CI22 succeeded: all eight first-party modules tested/built and46 Python checks passed. Local GUI test suite passed41 tests, including six new configuration/readiness lifecycle cases. Other backend binaries compiled for visibility were not installed.
- Downloaded artifact6915 wrapper:40,689,942 bytes, SHA256 `375d18d53f58d818e577a04020d21629212d387bfa1c1ce8821a0cfeeb76091e`. Forgejo's stored artifact size is not the downloaded wrapper size. All19 checksum targets and six deployed helper source bytes were verified by the coordinator.
- Installed `DunerealmsGUI.jar`1.1.35: SHA256 `887583ada3da1d09c5fa4ab675cb5387cc34682d68c72b4aa616d754809bf3b2`.
- Pack: `DuneRealms-Resources-a3dee6dfd8289b8c6d5c00b70b798661e96a62b9.zip`,17,082,715 bytes,1174 entries;304 models,304 item definitions and4 fonts validated.
- Pack SHA1 `c3aac94fc0265702aae4e4a6d03af3d4b3ae5ce3`; SHA256 `8553a730579fd5f594a21a9d213d065a2d4ef89d4ad272ea5230355e447dbc6e`.
- One server-owned UUID on all six: `c24c7cf5-a292-539d-971f-a96d8b838162`.
- Public immutable URL: https://www.dunerealms.com/downloads/DuneRealms-Resources-a3dee6dfd8289b8c6d5c00b70b798661e96a62b9.zip . Actual public bytes were checked against the built hash.

The pack bytes are identical to the earlier77cf candidate. GUI1.1.33 was never installed. GUI1.1.34/77cf was canaried on lobby and Arrakis only; the menu readiness failure held the remaining four. The correction changes readiness, not the artwork or JARVIS backend.

## Publication and installation

The built publisher staged the immutable file, preserved previous download routes, backed up the included nginx snippet and validated nginx before reload under the shared publication lock. The final snippet backup is `/etc/nginx/snippets/dunerealms-gui-download-v3.conf.before-menu-20261129T080321.191253Z`. The earlier77cf publication backup is `.before-menu-20261129T073927.921211Z`; its recorded snippet hash changed from `d62d091ecb3c1c5bebf13af3f751081b88b87a9b0c32138c249227bad31e132e` to `8d904b98c443913f0902a68340576ae2ccd5a93e7b93e0cea8215534abdc9b92`. Both immutable versions remain retained for rollback/history.

Exact built release files were hash-verified on both game hosts. Read-only plans passed the retained-backend ABI/hash guards. Each application selected only DunerealmsGUI.jar, backed up before replacement, stopped/restarted the verified existing service and wrote the owned menu/runtime configurations plus the four resource-pack properties. All other installed JAR hashes and UID/GID/modes, and every non-pack semantic server property, were verified unchanged. Paper's generated properties comment timestamp is not treated as byte-for-byte preservation.

| Server | Receipt under `/opt/dunerealms/backups/central-a3dee6d/` | Result |
| --- | --- | --- |
| lobby | `20261129T080452.478197Z/lobby/receipt.json` | PaperDone, GUI1.1.35 enabled; owner menu confirmation |
| arrakis | `20261129T080936.878496Z/arrakis/receipt.json` | PaperDone, GUI1.1.35 enabled |
| caladan | `20261129T081013.850457Z/caladan/receipt.json` | PaperDone, GUI1.1.35 enabled |
| giedi_prime | `20261129T081013.850457Z/giedi_prime/receipt.json` | PaperDone, GUI1.1.35 enabled |
| kaitain | `20261129T081013.850457Z/kaitain/receipt.json` | PaperDone, GUI1.1.35 enabled |
| sigma_draconis_iv | `20261129T081013.850457Z/sigma_draconis_iv/receipt.json` | PaperDone, GUI1.1.35 enabled |

Receipt3 and the same built explicit rollback CLI retain original JAR/config/property bytes and metadata. Refuse rollback over unknown later changes; never substitute guessed paths/ownership or deploy a manually patched JAR. No rollback of the final a3 release was required. The earlier e19 rollback is separately recorded in CANARY-RECOVERY-20261129.md and must not be conflated with this release.

## Readiness and connected-client evidence

The client's earlier missing default-font reference caused full pack rejection. The central build restores complete font/model closure. After central loading, the inspected client log no longer showed that missing-font/default-font failure. Custom item visibility was reported by the owner; this alone was not taken as proof of every asset or the new menu readiness.

The owner then demonstrated the menu-unavailable message. Exact Paper26.2-135 bytecode showed configuration-phase pack success is recorded on the connection without a Bukkit play-phase player event. GUI1.1.35 seeds readiness at join/startup only for the validated server-owned pin and actual SUCCESSFULLY_LOADED connection status, retains MCGUI.hasPack checks, revokes later matching pending/failure states and ignores unrelated UUIDs.

After the lobby update, the actual server log recorded central UUID loaded at08:09:08UTC (09:09:08 Europe/Brussels), and the owner explicitly confirmed “Menu opens.” This establishes one connected-client lobby menu success. It does not prove every world, equipment appearance, NPC interaction or callback.

## Known limits and preserved baseline issues

- Arrakis, Caladan, Giedi Prime and Sigma Draconis IV had no ERROR lines in the reviewed startup captures. Lobby's two JARVIS food/brewing projection failures (`chukka_cooked_meat`, `water_of_life`) matched prior baseline logs.
- Kaitain's25 Typewriter missing-entry signatures all matched `2026-11-29-2.log.gz` before this rollout. They were not repaired or claimed as new regressions here.
- Citizens conversion and broader rebuilt-backend/MySQL compatibility remain separate pending work. Existing backend bytes, permissions and earned progression were preserved.
- The comprehensive Dune redesign of ordinary vanilla blocks/items is a separate unfinished artwork task. This release contains supplied custom artwork and existing spice overrides; default ordinary blocks are expected. No Bedrock or all-equipment visual acceptance is claimed.

Acceptance for this bounded release is canonical tested source, verified immutable public pack, receipt-backed six-server installation/startup, retained backend/property checks, and the explicitly bounded lobby client confirmation. Future visual/gameplay coverage must be recorded separately.
