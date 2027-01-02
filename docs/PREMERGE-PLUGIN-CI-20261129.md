# Pre-merge plugin build coverage

The canonical workflow remains `DuneRealms Plugin CI`, job `plugins`. Every branch push runs the same exact-revision build, including documentation-only branches. There are no path filters. Manual dispatch remains available, but it is not a substitute for the real push status.

The coordinator observed the Forgejo status context `DuneRealms Plugin CI / plugins (push)` on the merged67db push. Before enabling protection, verify this exact context also succeeds on this PR head from its branch push. Do not invent a check name or treat workflow-dispatch success as a populated commit status.

The build still compiles and tests all eight first-party source modules and runs the existing retained-backend ABI, installer/rollback, resource-pack, artwork and pack-property regression checks. The new policy tests reject narrowed branch/path coverage, context renames, missing modules/checks, unpinned checkout and skipped/ignored validation failures.

The proposed main protection requires the observed push context, blocks direct pushes including administrators, requires current-base candidates, blocks rejected reviews, and requires zero human approvals. This records the intended configuration; it does not establish that the server setting has been applied. The coordinator must verify the actual server configuration separately.

Real MCGUI renderer checks use the pinned private runtime locally. This workflow does not install or expose that runtime and does not claim renderer or connected-client acceptance in CI. Preserve the existing local renderer requirements in AGENTS.md.

This change affects CI policy and release evidence only. Do not install its documentation build over the verified runtime release. Complete the final deployment evidence and backup before starting the separate Beta1.0.2.0 Pillager Update PR.
