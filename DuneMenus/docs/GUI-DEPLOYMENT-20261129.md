# GUI deployment evidence — 29 November 2026

## Delivered boundary

Runtime source **0ca1584d835cbc0f329fa43e4c0ae95b9e13dcfe**, PR3, canonical CI17/API986/job999 passed. Artifact6630 was independently checked on the three deployment hosts: all18 members matched; the five deployment/helper scripts and public-signature ABI fixture matched committed source. The release manifest SHA256 is `0d1b185605cd81a5c5dda9afd5f3574d02621e707fc3aea939bc71c0670987a1`. Full member hashes are in [artifact-members.json](evidence/gui-0ca1584/artifact-members.json).

This record documents installation and server startup, not connected-client acceptance. It is documentation only: do not deploy artifacts produced from this documentation commit or replace the installed runtime source0ca1584.

The incoming first-party set was DuneMenus2.0.1, DunerealmsGUI1.1.32 and DuneNPC1.0.0, plus DuneLobby1.1.0 on lobby only. All working JARVIS, Essentials, Core and Terrain binaries remained installed. The guarded inventory mode verified actual retained backend hashes,69 required frontend ABI descriptors, and current file metadata before installation. No ChestCommands was introduced. The DuneNPC backend remains present.

## Authorised host operations and recovery

The coordinating chat alone performed host operations. This plugin chat used local source, Git, PRs and CI; it did not use SSH. Actual existing roots were verified as `/opt/dunerealms/lobby` and `/opt/dunerealms/servers/{planet}`, with existing `dune-*.service` units and dune UID988/GID988 ownership. No network bootstrap installer, world regeneration or schema workaround was used.

The existing MCGUI0.8.6 prerequisite was privately staged on both game hosts with SHA256 `69a454291cc27c36cdbc680bfbde245a90a3913de53cc1591c502a5a49124300`, root-owned0600. Staging was separate from installation. The public release contains no vendor runtime JAR. The built installer subsequently copied the verified prerequisite with service-readable ownership; the private staged source stayed private. Existing Paper26.2-135/Java25 was retained.

The first e19 lobby canary exposed PostgreSQL UUID DDL in rebuilt Essentials against actual MySQL. Wider rollout stopped; no planets had been installed. The coordinator manually restored checksum-verified original files from the e19 receipt, then verified original Paper startup. Original owner metadata had not been recorded by that legacy receipt: recovered original JARs were explicitly restored to independently verified dune988:988/mode0644, not claimed as metadata recovered from the receipt. See [the recovery record](CANARY-RECOVERY-20261129.md). The final guarded release excluded rebuilt backend modules and added tested explicit receipt rollback for application-level readiness failure. The rebuilt Essentials MySQL defect remains unresolved.

Both immutable menu packs were published through their exact CI-built publisher, retaining all earlier download routes. The final URL is `https://www.dunerealms.com/downloads/DuneRealms-Menu-0ca1584d835cbc0f329fa43e4c0ae95b9e13dcfe.zip`; SHA256 `fa8d3abecd44984572146fc6e600b8893a33a5f0d0819154285f3f8fa20603d5`, SHA1 `c0775e6a629d83b651ba50e6aa923c1437ec5abe`,1753375bytes. It contains116 MCGUI transport entries plus75 namespaced additions and389 item-card mappings; no vanilla world-texture replacements. Built publication used the existing public download store and included nginx snippet. Final snippet backup: `/etc/nginx/snippets/dunerealms-gui-download-v3.conf.before-menu-20261129T025220.729925Z`; previous SHA256 `878e1060fd1cf0160424852025f26b68f04ce39996a0157dbedb45b5308fceb6`, final `d62d091ecb3c1c5bebf13af3f751081b88b87a9b0c32138c249227bad31e132e`. Nginx validation/reload and actual public pack bytes were verified. Existing original worldpack routes stayed present.

## Installed and started

Times below are Europe/Brussels on29 November2026. UTC receipt timestamps remain unchanged in paths.

| Backend | Paper Done | Startup duration | Receipt directory under `/opt/dunerealms/backups/gui-0ca1584/` |
| --- | --- | --- | --- |
| lobby |03:54:25|84.001s|`20261129T025254.995615Z/lobby/`|
| arrakis |03:57:48|23.664s|`20261129T025721.237213Z/arrakis/`|
| caladan |04:00:25|43.373s|`20261129T025938.268932Z/caladan/`|
| giedi_prime |04:00:25|41.597s|`20261129T025938.268932Z/giedi_prime/`|
| kaitain |04:00:31|44.778s|`20261129T025938.268932Z/kaitain/`|
| sigma_draconis_iv |04:00:32|42.794s|`20261129T025938.268932Z/sigma_draconis_iv/`|

Each directory contains receipt.json. All six services became active, reached Paper Done and enabled MCGUI0.8.6, DunerealmsGUI1.1.32 and DuneMenus2.0.1. Incoming JAR/configuration hashes and retained backend hashes plus UID/GID/mode were independently checked after startup. Planet Terrain hashes remained unchanged. [Planet post-start evidence](evidence/gui-0ca1584/planet-poststart-verified.json) records each receipt and canonical property hash.

All planet server.properties semantic fields, including resource-pack URL/SHA1/required, matched independently captured pre-start values. Lobby original pack fields matched the independent28November manifest. Paper rewrote its generated comment timestamp; full properties-file byte equality is explicitly NOT claimed. Neither built installer nor publisher writes server.properties. All six original public world ZIPs matched28November SHA1/SHA256/size; see [worldpack evidence](evidence/gui-0ca1584/worldpack-store-verification.json).

No new error/exception signatures were identified against each planet's prior28November startup. Existing ImageFrame8517 warnings and Kaitain Typewriter errors were confirmed in pre-GUI archives. Lobby native-food projection warnings also predate this rollout. These baseline defects are not fixed by installing the GUI.

Independent final Minecraft protocol status checks also passed on all six backends: each responded as Paper26.2 with zero players online. See [protocol-health evidence](evidence/gui-0ca1584/minecraft-status-verified.json). This establishes server reachability, not player interaction. The coordinator also rechecked the existing website health and corrected custom-item metadata after the deployment operations; those remain separate website scope.

## Checks and remaining acceptance

Canonical CI built/tested all eight source modules and passed34 Python checks:5 ABI,6 rollback,10 installer,9 config/publisher and4 resource-pack tests. The local final-source real MCGUI renderer passed15 menu families/152 direct action hitboxes, including long labels and scrolling. This is renderer evidence, not proof of a connected Minecraft client.

Connected-client pack acceptance, NPC click-to-menu behavior, visual comparison with the supplied ZIP and live action/callback interaction remain to be checked in-game. No exact preview-artwork parity claim is made. Citizens conversion remains deferred because no approved compatible vendor runtime was available. Broader gameplay/backend changes, including rebuilt Essentials MySQL compatibility, are deferred; the installed original backends remain authoritative. No additional features or economy/data migrations are part of this record.
