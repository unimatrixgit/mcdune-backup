# CP V2 owner-directed rollout

## Current instructions

- Complete Imperial Bureau first. Once it is complete and verified, replace V1 with V2; finish the remaining V2 workspaces afterward.
- Deliver batches of two or three related pages, with a commit link and a live preview URL after each verified publication.
- Reuse working V1 contracts, retaining current APIs and authorization. Recode where adapting is slower or less reliable.
- For every component, repair and verify its public counterpart in the same batch. Newsroom includes portal news; Tribunal includes the public ban list; citizen identity includes public passports; roster changes include Staff. Do not rebuild the entire portal separately before its component integrations work.
- Every page uses the approved Dev/Alpha template, artwork and compact tables with filtering, sorting, pagination and details. Preserve existing editorial content and account assignments.
- Forum, support and shop may reuse their native services. Verify login, permissions, embedded navigation and sizing; checkout needs its own verification.
- Prepare Alpha 1.0.1.0 after the CP milestone. At that point close obsolete pull requests while retaining history and preserving unfinished work.
- Server-root cleanup is requested: inventory and reversibly archive obsolete work files. Active services, credentials and rollback paths are protected. Forty inactive regular `.log` files older than seven days were reversibly archived after checking open file descriptors and service/cron/local-script references; manifest `/root/_work-archive/20261112/inactive-logs-manifest.json`. Remaining root contents have not been cleaned.

## Verified news recovery

PR 250 / merge `0b94f94aecbe83744ff565cbedc441e1debc0f05` published the new Newsroom interface and three Bureau service layouts. The latter explicitly distinguish connected catalogue reads from missing administrative services.

PR 252 / merge `7381bc88f60979786ec561af5bcb66b5f596ba31` restored editorial routing ahead of the legacy Discord feed and registered the existing Newsroom read/publish permission nodes. The owner account was already `owners`; its assignments were not modified.

Verified live: public news API returned 15 existing articles; signed-in Newsroom loaded the same 15 records with enabled editor controls; the portal displayed existing articles, original authors and forum links. No production article was created, edited or deleted for verification. CI passed before deployment; the prior application slot is retained for rollback.

## Work retained

Citizen Passport and Personal Records components are retained in the named local Git stash `Preserve owner-requested citizen passport and personal records until Bureau cutover batch`. They are not published or certified complete. Restore deliberately after the Bureau batch; do not discard this work.

PR #253 / merge `f7028d66ade93466dd503c09a62570dbdf6905d0` is live. Browser verification: Tribunal loaded 194 retained records with live/global source status; case details and confirmation-gated controls rendered; Evidence Registry loaded the selected case and authorised upload form. The public register displayed 186 records; portal rendered five news cards, three recent bans and three appeal decisions. No ban was removed and no evidence was submitted.

PR #254 / merge `afa90268bb2edb2fa7a9facfb58338b8cb9c6479` is live. Signed-in ticket desk, support administration and native forum workspace verified inside V2. The forum exact-origin sizing handshake reported 6,738 px and removed the internal scrollbar. Screenshot evidence is saved in the project `output/cp-v2-proof/` folder.

Deployment initially rolled back because curl returned HTTP/2 framing error 16 immediately after nginx reload. The root-owned promoter retains all public HTTP 200 checks and rollback, now retries transient transport errors twice and parses an exact final status marker separately from diagnostic output. After the fix, both releases passed public checks and were deployed with prior slots retained. Review/backups are in `/var/lib/dunerealms-ci-promote/`.

Next batch: Exchange Authority, native Merchant Directorate, public market pause handling and original-date moderation ordering. Local checks passed; publication/browser verification pending.


## News delivery recovery and Bureau continuation

- PR #256 / merge `ad5b54922939a547146491835ab48cc6fb5539f1`: the dedicated news-delivery service is active independently of blue/green web slots. Actual pending article `c0aec636-9b1b-4ee1-83e1-bbf3a123edd8` was delivered by the original outboxes: Discord message `1570530366366679194` and forum thread `19`. Discord message was independently retrieved; forum public-page verification was left to the owner. No synthetic announcement created.
- PR #257 / source `9e41eec3f8601a334b4a658684c868c922e4a4c0`: Campaign Directorate, embedded Network Command and public world-status route. Eight targeted tests passed; feature CI 99 passed. Merge `6eaa72a1c1e4c1e131b359c46e8ee692f8ffb643`; live verification pending at this checkpoint.
- Merchant Directorate verified signed in inside the CP frame. No production catalogue mutation performed.
- Static CP release was behind the API release; explicitly ran the approved publisher to synchronize `ad5b549`. New builds must be published only after matching CI/build completion.
- Exchange live verification exposed unaliased MySQL cast fields; PR #258 fixes the production query aliases with a real adapter regression test. Do not mark Exchange complete before the corrected live contract is verified.


## Verified Bureau follow-through

- Static and API release synchronized to PR #258 merge `a9566b22469b6dfa759d0f77abe85f3a2c3c97da`. Campaign editor showed Buried Thunder revision 1 with the saved key, description, schedule and hidden/enabled flags. No mutation submitted. Exchange listing register showed two actual prices, 21.01 and 1.00 DM.
- PR #259 source `d0b11c595ee6b1484b34acb02661f7080c127df9`, merge `a2fe71b4870b5ae26d35e97803d72ee3f64d4805`: Network operator configuration referenced the owner's obsolete username. Configured the same two existing accounts using immutable IDs, with username fallback only when no IDs are configured. Roles unchanged. Five targeted tests and feature/main CI passed. Approved blue/green rollout verified seven active game/network services in the embedded owner workspace; no console or power action submitted.
- PR #260 source `301f33727e983c4b10ca9396e5551ae370bee8b2`: new Kit Directorate/Publications editor supports the existing server-studio actions, preserving optimistic revisions and paid receipts. Three targeted contract tests, build and feature CI passed. Merged; live verification pending at this checkpoint.

## Owner migration decision — after V2 completion

Move the entire DuneRealms website/API/databases, Forgejo repositories and related services, runners, build workflow and SSH access from the old Debian/YouSMP host to the DuneRealms MC host. Establish a clean Forgejo installation and a clean V2 main, preserving prior Git/ticket/release history separately. Verify the migrated systems before cutover. Only after successful migration remove old DuneRealms installations and credentials; YouSMP, other projects and shared services stay intact. No migration or destructive reset is authorised for execution before V2 completion.


## Kit batch live verification

PR #260 merged as `b1030f20d2e2c32025227e12778a2ab70a8476e5`. Feature CI 105 and main CI 106 passed. Matching immutable API and static CP releases published. Verified both server-kits and kit-publishing entry points; saved Legendary Tavren II Aedrecht revision 2, published status, stored colour/lore and 2,000 DM price opened correctly. Confirmation button disabled without its checkbox. Live catalogue returned two actual products at 1,600 and 2,000 DM. No design save, publication, archive, redemption or purchase submitted. Screenshot evidence: output/cp-v2-proof/kit-editor-live-20261112.png and network-command-live-20261112.png in the project workspace. Bureau checklist now 19/25 completed; full V2 19/97.


## Community and item batch verified live

PR #261 source `713d132f90580b4cbb753131e7ad4d30578e8107`, merge `11b1f9c3ec8768329097c7a390082f97178016e0`. Feature CI 107 and main CI 108 passed. API and static CP releases match the merge. Item Registry returned eight authored definitions; item details showed artwork and retained lore. Unsigned catalogue requests return 401. Public armoury returns 200 and includes the item-catalogue script in source; public campaigns endpoint returns 200 with zero campaigns, matching the CP. Community owner management access and fixed-month goal form verified; confirmation unchecked and submission disabled. No production goal, verified total, reward release or financial operation submitted. Existing Imperial Revenue page also verified read-only: 100,000 DM and fourteen returned statement rows. Screenshots in project output/cp-v2-proof: item-register-live-20261112.png, community-treasury-live-20261112.png, imperial-revenue-live-20261112.png.

Checklist: 22/25 Imperial Bureau entries ready for the available Alpha contracts. Remaining: Claim Registry (no verified staff delivery API), Hosting Command and Development Approvals. Missing item definition/publication APIs remain explicit unavailable integrations; the completed item register does not imply authoring is live.


## Latest owner navigation and style direction

DuneForge now combines Dev Control and DuneGit as one workspace: Dev categories on the left, DuneGit on the right. Development Approvals leaves Imperial Bureau; its legacy Bureau hash redirects to DuneForge. Existing Dev overview stays unchanged on Support. Existing native Dev workflows and Git account/repository services are reused, with their own permission checks. Further engineering integrations retain explicit pending states. Owner confirmed rebuild order remains Bureau → My Realm/User → Imperial Post → Postbank → CHOAM → DuneForge; do not expand engineering work ahead of My Realm.

New pages use one artwork-banner title through the explicit shellHost template option. Keep old page styling unchanged until the final consolidated style pass, as requested by the owner. Do not run that old-page style migration now.


## Owner-approved design-only batch

All new, previously unimplemented menu pages are now authored design workbenches before further integration work. The V1 comparison script `website/scripts/audit-cp-v2-design.mjs` inventories 90 canonical menu entries: 36 new design pages, 31 preserved implemented adapters/pages, and 23 V1 integration entries to handle next. There are no uncovered new menus. The 36 specifications contain 118 feature tabs. Companies is one workbench with eight logical tabs instead of eight User links; nine old company hashes are retained as tab aliases across My Realm and CHOAM.

The design renderer supports local sample creation/editing/removal, review confirmation, search, sorting, status filters, paging, details, workflow-state previews, attachment metadata, sample charting and local JSON download. It has no network or persistent-storage calls. Every page carries a design-only notice; records are prefixed PREVIEW and are destroyed on navigation. No backend integration, accounts, mail, payments, offices, game state or private receipts are changed. All newly designed pages use the single-title artwork banner. Existing integrated page styles remain untouched until the final style batch.

The User Passport/Profile integration WIP was preserved in a named Git stash while this priority batch runs. Resume User/My Realm immediately after publication, then Imperial Post, Postbank, CHOAM and DuneForge. Owner will perform manual UI review; do not spend time on browser verification unless a concrete reported issue requires it. Continue automated build and deployment safeguards.
