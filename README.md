# DuneRealms recovery source backup

This repository combines the latest reviewed source from the two canonical DuneGit repositories. Development and deployment remain in `unimatrix/plugins` and `unimatrix/web`; this backup does not replace either repository or production data.

`BACKUP-SOURCES.json` records the exact source commits and successful checks. Original source instructions and READMEs are retained in `backup-source-docs/`. All code and asset entries are copied by their original Git blob identity; only these backup metadata files and the combined root attributes are new.

The snapshot includes the story-arc journal, authored artwork and website navigation repair, native anvil Elytra merge, and all other code already merged in those source heads. Merged source can contain work staged for a later release: this is not a claim that every plugin in the tree is deployed.

The website's repository-scope tests must run in its canonical standalone repository, rather than against this combined recovery layout. No credentials, account databases, server profiles or local build folders are included.
