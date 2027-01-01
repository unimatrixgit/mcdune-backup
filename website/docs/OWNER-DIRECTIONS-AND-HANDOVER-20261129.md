# Current owner decisions and release handover — 29 November 2026

This file records the current task, verified evidence and remaining work for
web PR619. It supersedes conflicting historical combined-repository plans.
Do not infer completion from a plan, artifact upload or a message saying
"done". Report local, pushed, merged and live states separately.

## Repository ownership

- `unimatrix/fallback` was renamed to `unimatrix/plugins` (repository ID12).
  It owns Minecraft plugins, GUI code, resource packs and server rollout.
- `unimatrix/MC` was renamed to `unimatrix/web` (repository ID1).
  It owns website pages, control panels, APIs and website deployment.
- `dev/MC` remains a development reference. Its `main` was the older
  `0a11a18274cb29af45f30377fd396df4e771d2c2` production baseline when checked.
- The latest dev website subtree, from `work/dunemenus-cutover-parity`, was
  `331b838f51fe54380b0ce1f56d6351bbc28bf372`, exactly matching the website
  already in the new web repository. The new item-card artwork and cookbook
  were already there. An older dev/main import would be a regression.
- `https://github.com/unimatrixgit/mcdune-backup` is a recovery backup only.
  The owner expressly said to keep it in case something breaks; it is not
  authority to reset or replace current source.
- The earlier proposal to delete the combined upstream repository is
  superseded by the rename/split. Do not delete `unimatrix/web`.

## Mandatory build and access rules

The owner's latest instruction is: "no custom plugins, no custom pages,
EVERYTHING goes through a build from hence forth."

- Every plugin, page, asset and configuration alteration must be committed
  and pass through the build before publication. No ad hoc replacement JAR,
  hand-copied page or undocumented production patch.
- Code locally, test, commit to a review branch and push a PR. Keep web and
  plugin changes separate. Never treat uploaded artifacts as installed ones.
- Local PC access and HTTPS Git work are authorised. Do not repeatedly ask
  for task approval for already authorised routine work.
- Only the designated web/scope coordinating chat may use SSH, and only to
  resolve blockers. The plugin chat and other agents do not inherit SSH access.
- Any necessary SSH alteration must be reflected in committed source or
  deployment configuration, with verification, so the next build retains it.
- Credentials belong only in existing private stores. Do not put keys,
  tokens, passwords, signatures or credential-bearing URLs in this handover,
  source, PR text, build output or ordinary artifacts.
- The owner delegates routine implementation decisions on blockers to the
  coordinator. An automatic approval rejection must still be honoured;
  do not retry the same rejected merge through another transport.

## Web PR619: code and evidence

PR: `https://www.dunerealms.com/git/unimatrix/web/pulls/619`

Branch: `work/web-only-source-and-forge-link-20261129`

Code commit: `207002b48ae0820d0d20ed7ab4f6650054c00409`

- Removes plugin modules, game-server source/configuration, world archives,
  resource-pack sources, old plugin workflows and unrelated root materials
  from the current website tree. This is pushed in PR619, not yet on web/main.
- Retains only the cookbook's necessary web inputs in `website/data/cookbook`.
  All 32 recipe records and 16 emitted icon byte hashes match the previous
  published catalogue. Provenance is in `source-manifest.json`.
- Moves website editor export utilities into `website/scripts`. The remaining
  `tools/README.md` is a compatibility input for the previously installed
  staging command (`git archive COMMIT website tools`); it contains no plugin
  tooling. The committed staging script now archives only `website`.
- Adds signed `HQ1` item-design metadata support to both private and public
  Exchange listings. It checks HMAC, registered template and material before
  showing the saved name, quality, MK, lore and enchantments. It does not
  issue items, modify listings or invent item stats.
- Restores a shared-menu DuneForge link and points the footer's DuneGit link
  at the root repository register instead of the retired combined repo URL.

Verification for that code commit:

- Local production build passed: 2,534 embedded assets.
- Targeted checks: 28 passed.
- Complete local suite with loopback access: 1,846 total, 1,840 passed,
  6 skipped, zero failed. The earlier restricted run had environmental
  loopback failures; do not report it as a production regression.
- Linux CI: run909 / API970 / job983 passed.
  `https://www.dunerealms.com/git/unimatrix/web/actions/runs/909`
- No SSH alteration or live website deployment is claimed for PR619.
- PR618 previously integrated the workflow-only separation at
  `af8c0e463f7204392a478834e2005ff69a5ff819` and is closed. It did not remove
  the physical plugin source directories; that is PR619's job.

## Item-card investigation

The owner observed that cobblestone showed quality/MK while a custom item did
not. The live public response confirmed:

- Listing9: Paul's Chopper, seller J.A.R.V.I.S. HQ, origin `jarvis-hq`, no
  quality, MK or native metadata in the response before this fix.
- Cobblestone listings4/5: Common, MK1, native metadata present.
- Memorial bone listing3: Legendary, MK14, S1, native metadata present.

The retained connector supports compressed Bukkit NBT and signed HQ1 designs;
the website only decoded the former. A real Bukkit memorial-bone fixture
already validates its stored grade. Do not erase existing metadata or assign
grades merely from the material name. The new tests cover valid HQ designs,
invalid signatures, missing credentials, template/material mismatches and
public-field redaction. Live verification of Paul's Chopper remains required
after the code and matching server configuration are published.

## One shared header and footer: requirement and open verification

The owner has repeatedly required ONE shared header and footer across the
portal, CP and all website surfaces. Do not solve this by maintaining two
similar-looking implementations.

- Canonical header sources: `website/scripts/main-menu.mjs`,
  `homepage-header.mjs`, `portal-navigation.mjs` and `site-chrome.mjs`.
- DuneForge workspace route: `https://cp.dunerealms.com/#forge/git-workspace`.
  PR619 adds it to the shared My Account menu.
- The CP workspace switch labelled the Forge workspace "Development"
  in `renderComfortNavigation` even though its registry label is DuneForge.
  The follow-up navigation fix uses the registered workspace label and retains
  the existing route and access-filtered workspace list. Its regression check
  verifies the DuneForge button, destination and absence without Forge access.
- The public live portal and CP were compared directly: their returned
  header HTML, footer HTML and header runtime bytes were identical at the
  check. Both runtimes were 26,971 characters and contained the shared mount.
  This does not prove the signed-in rendered views or cached browser state
  match. The owner's reported visual difference still needs rendered,
  signed-in verification; do not claim it is fixed from source equality alone.
- An in-app browser check reached the live CP sign-in shell and confirmed
  the shared public navigation, but no signed-in session was available there.
  No account was signed in or altered for this check.
- Pending: verify the signed-in rendering, remove the actual cause of any
  visual divergence, keep workspace navigation distinct from global chrome,
  and publish through the build. Do not replace the canonical shared header
  with a second CP-specific header.

## Plugin coordination and corrected GUI acceptance

Coordinated chat: `01a224a7-103d-7b31-9afd-392a75dc0fd9` (plugins).

The owner requires the actual GUI interface from the supplied DuneMenus ZIP,
with the existing working JARVIS backend and actions connected. Restyling
the old renderer was explicitly rejected as insufficient. Do not roll out
that restyle as fulfilment of the replacement requirement.

- Plugin PR1 at `b11145bfbbf2f43c72fa186094d82e5739dd1bff` passed all seven
  module builds/tests and resource-pack checks in plugin CI9/API969/job982.
- The owner directly approved that exact merge after automatic review
  required approval for the 5,903-file cleanup. Verified plugins/main now
  equals that exact tested commit. The agent reported PR1 closed after
  Forgejo left its merged flag stale following the fast-forward.
- That merge is NOT proof of deployment and does NOT complete the later GUI
  correction. The plugin chat has been prompted to continue the actual GUI
  replacement with original JARVIS functions retained.
- Resource-pack evidence from the CI artifact: 917 entries, 75 additive
  assets, 389 item-card mappings. CI ZIP SHA256:
  `2a11edeaeb5be5dfd535de62f3ccaa4d79cd4b00fb74980cc4ee9d314f896db8`.
  Use the CI artifact; the Windows local ZIP had different newline bytes.
- The historical DuneMenus installer removes the retained GUI JARs/data.
  It is incompatible with the approved backend-preservation scope and must
  not be used. No verified compatible fleet-deployment hook was identified.
- Gateway discovery and a read-only `id` probe on the registered migration
  server failed before returning remote output. No server change occurred;
  this is not proof that the game servers are down. Any access/rollout fix
  remains coordinator-only and must be codified in the build configuration.
- Follow-up: direct SSH using the existing local private-key store succeeded
  for the already registered `dev` account. No key was disclosed or created.
  Read-only inspection found the installed staging checkout still fetches
  the old combined MC remote and has a divergent worktree HEAD. Do not reset
  that worktree. The trigger and builder now pin the canonical web main fetch
  in committed source, and the build emits a hashed operational-script package.
  Bootstrap installation completed from the exact tested CI package, as recorded
  below. The divergent staging worktree was preserved.
- Existing actual functions, NPC callbacks, JARVIS integration and earned
  player progress must survive the interface replacement. Validate mappings,
  artifact hashes, installed versions and in-game operation before claiming
  the rollout works.

## Monitoring and immediate next steps

- The owner asked the coordinator to check the plugin chat roughly every
  20 minutes, prompt it to continue and resolve bounded implementation
  blockers. Stop monitoring once verified work is finished. No recurring
  automation/timer was created in this task.
- PR619 publication is complete and independently verified below. Preserve
  the exact source/build/deployment evidence; do not repeat its source cleanup.
- Finish the one-header/footer rendered verification and DuneForge naming.
- Keep the plugin chat moving on the actual GUI replacement, not the already
  rejected old-renderer restyle. Do not deploy through the incompatible
  historical installer or fabricate a fleet path.

## Verified operational bootstrap, 29 November 2026

The coordinating chat installed only the two existing deployment entrypoints
from CI913/API974 artifact6467, `DuneRealms-Website-Operations`, built from
`4f6b49918b65b126baeab43fbc9db4d9959866cc`. Downloaded ZIP SHA256:
`4e7a58084e942f5d63254cc23b5b2ab2267875ec46220e5b22c939a4e4070d05`.

The archive's exact file list, source repository/commit, sizes and per-file
hashes were verified against the committed source and manifest, then checked
again on the server. Both scripts passed `bash -n`. The build service was
inactive. Atomic replacements were root-owned mode0755, and their installed
bytes matched the artifact. No staging worktree reset, application publication,
role/account change or game-server change occurred during this bootstrap.

| Existing target | Previous SHA256 | Installed SHA256 |
| --- | --- | --- |
| `/usr/local/bin/dunerealms-ci-trigger` | `8a080ea8878d30a94edc1a14d4de0ad660a4da82a19a5c8fefe2c8fd2c5dccb7` | `08f15b7df22eecdd89530a8a6e650ef6b5de8bb8258171893c804ac646d04ef9` |
| `/usr/local/bin/dunerealms-build-release` | `4acf4ce5851b2612dc34525c87a0b099b758b7844514708adafb9f700e7f737e` | `7a9772abdc0638c87afd6e710971ce7266f6e0ef76366ebb4df8fa5939c469e1` |

The first bootstrap verification stopped before mutation because its assumed
shebang differed from the trigger's actual committed `#!/bin/bash`. Verification
was corrected to accept the two real committed Bash shebangs; hashes and all
other checks stayed unchanged. The subsequent bounded installation succeeded.
Main-only commit verification remains enabled. Live website publication and
post-deployment item/header checks remain separate steps.

A subsequent staging-input audit found that the full website suite checks
`tools/README.md` and `.forgejo/workflows` as repository boundaries. The builder
archive must retain these web-owned policy inputs as well as `website`; otherwise
the same passing CI suite would fail in staging. This correction and its
regression check are committed for the next CI-built operations package.
The first installed builder hash above is superseded only after that package
passes and its new installed hash is recorded. No website release was attempted
through the incomplete staging archive.

## Website publication verified, 29 November 2026

- Code commit `ae75883918cc6e3e5c41c92fcbd669d2db445e99` passed review-branch
  CI915/API980/job993. The merge API accepted the fast-forward, and actual
  `web/main` was independently verified at the same exact commit. Forgejo
  left PR619's `merged` flag false with base=head; the already integrated
  review was closed without repeating a merge.
- Canonical main CI916/API981/job994 passed every stage, including website
  artifact upload and the restricted deployment trigger. The staging builder
  separately passed the full suite (103581ms) and wrote the same built commit.
- The promoter published that commit in the blue slot, stopped retired workers
  and retained the previous release `ci-2c09836b60a2458d70b383c8d04bfefb70da580b`
  for rollback. Public `/ci-build.json` independently returned the exact new
  commit; portal, CP and root DuneGit all returned HTTP200.
- The corrected operations package was CI915/API980 artifact6515, source
  `ae75883918cc6e3e5c41c92fcbd669d2db445e99`, ZIP SHA256
  `8e38cd199c988978000e9e507f70e011b7b1fc154b2b8d00d93a24ca90756395`.
  It was validated against committed bytes and installed at the same two
  existing targets. Trigger hash remains
  `08f15b7df22eecdd89530a8a6e650ef6b5de8bb8258171893c804ac646d04ef9`;
  builder hash is now
  `12c2c9b5667ee4e4710c713c5d20c8baf1d693bc6b1c74f5bdc768e75d4f3282`.
  This supersedes the earlier builder hash and pending-bootstrap notes.
- `web/main` root contains only `.forgejo`, Git configuration, instructions/
  scope docs, the documentation-only `tools` folder, and `website`. No active
  DuneNPC or other game/plugin tree remains. Git history was retained.
- Live public Exchange listing9 now reports Paul's Chopper's verified signed
  design: Legendary, equipmentMark14, S1, its published lore and Efficiency7/
  Unbreaking4/Fortune4/Mending1. The former missing HQ metadata is fixed live.
  Cobblestone listing5 still reports native Common/MK1; memorial bone listing3
  retains native Legendary/MK14/S1. These are stored metadata, not material
  guesses. No item or account data was edited to achieve this result.
- The live portal and CP shared header runtimes are identical, 27084bytes,
  SHA256 `ce739597a75efe7830bef23b72a71ec41bbc300064c4db13540874ecca55b07b`,
  and both expose the restored DuneForge route. Signed-in visual verification
  remains outstanding. Native Firefox inspection was stopped by the UI tool
  because it cannot enforce browser URL policy there; no workaround was used.

## Plugin follow-up after website publication

The plugin chat received the existing private MCGUI0.8.6 runtime as a read-only
test input, SHA256
`69a454291cc27c36cdbc680bfbde245a90a3913de53cc1591c502a5a49124300`.
It reported actual-engine rendering and152 hitboxes across15 menu families,
plus a committed optional renderer check and a manifest-driven fleet installer.
Those reports do not prove connected-client/NPC operation or deployment.

The coordinator resolved the active game-host inventory through the existing
private store and read-only live inspection: all five actual planet units were
active. The failed Arrakis unit on the gateway was a retired local copy; do not
restart it or confuse it with the active planet backend. Existing MCGUI and
DunerealmsGUI JARs are absent from the current six backend plugin directories.
Incoming built DunerealmsGUI and a hash-verified private third-party runtime
provisioning contract are required before attempting GUI rollout. No game
server mutation was performed during this website release. Never use the
historical destructive GUI installer.
