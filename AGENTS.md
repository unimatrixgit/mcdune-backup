# DuneRealms plugin development

- Production plugin source is `unimatrix/plugins:main`. Website source is `unimatrix/web`; do not edit it from this repository.
- Use local Git for source edits and commits, and Composio for DuneGit PRs and CI. No SSH without explicit user authorization.
- Reuse the current open PR. Never push directly to main or merge/deploy without owner authorization.
- Keep the working JARVIS backend and permissions. The supplied DuneMenus ZIP defines presentation, not replacement backend logic. Keep DuneNPC.jar.
- Do not add ChestCommands, duplicate menus or confirmation screens.
- Keep this repository limited to plugins, shared source, resources, tests and required build/CI inputs.
- Record exact source commit, JAR filenames/versions and SHA-256 hashes. Test and build the recorded revision; distinguish artifacts, merge and actual verified deployment.
- Never commit credentials or print tokens/private keys. No real financial transactions or world regeneration.
- Preserve unrelated local work and earned player progression. Treat expected migration of explicitly requested NPC types separately from deleting gameplay data.