# DuneRealms website

Production source: [unimatrix/web](https://www.dunerealms.com/git/unimatrix/web). Minecraft plugins, resource packs, worlds and server deployment belong to [unimatrix/plugins](https://www.dunerealms.com/git/unimatrix/plugins).

## Build and test

Use Node 22 and pnpm. From `website`, run `pnpm install --frozen-lockfile`, `pnpm build` and `pnpm test`. Run the deployment policy checks with `node --test .forgejo/tests/web-deploy.test.mjs` and `python3 -m unittest discover -s website/ops -p 'test_*.py'`.

The existing Forgejo website workflow tests review branches without deployment. Only the canonical `unimatrix/web` main branch can publish. Never claim a live release from a build or artifact upload alone.

The cookbook owns its required versioned data in `website/data/cookbook`; it does not read plugin source directories. Shared navigation exposes DuneForge at `https://cp.dunerealms.com/#forge/git-workspace` and the DuneGit register at `https://www.dunerealms.com/git/`.
