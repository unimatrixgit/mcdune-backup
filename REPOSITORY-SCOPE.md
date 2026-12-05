# Website repository

`unimatrix/web` is the website production repository. `unimatrix/plugins` owns Minecraft plugins, resource packs and game-server rollout.

The website workflows build, test and publish only the website. Minecraft plugin, kit-delivery and resource-pack workflows are not active here. Existing source history is retained; it does not authorise cross-deployment.

The latest development website tree (`331b838f51fe54380b0ce1f56d6351bbc28bf372`, from `dev/MC` branch `work/dunemenus-cutover-parity`) was already present on `web/main` when the repositories were separated on 29 November 2026. It contains the updated item-card artwork and cookbook. No older development snapshot should replace it.

Use Composio for repository and CI operations. Direct server SSH requires explicit owner authorisation. A CI artifact upload is not proof of live deployment.

Minecraft source, resource packs, server configuration and world archives are removed from the current website tree. The cookbook retains its required versioned inputs under `website/data/cookbook`; its published recipe output and icon bytes are verified unchanged. Website editor export utilities live in `website/scripts`. The small `tools/README.md` exists only to keep the previously installed website staging command compatible during the repository transition.
