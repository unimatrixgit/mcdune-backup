# CP V2 rebuild checklist

Rebuild the control panel with newly authored V2 components, using V1 as a functional reference and retaining the approved V2 design. Imperial Bureau is first. DuneGit is excluded.

97 navigation entries are tracked: 22 completed and 75 remaining. A shared page appearing in two workspaces is tracked at both entry points so routing and permission checks are verified in each location.

## Completion rule

A finished page implements its available API-backed functionality in the approved Alpha design, with tested permissions and behavior. Missing API capabilities have explicit placeholders and integration notes. A placeholder does not claim a working feature. User-approved completed pages stay complete and are not reopened. Existing V1 UI code is not copied into V2.

For a missing API, prepare the contract and implementation separately. Keep the corresponding V2 module visibly unavailable until the API is usable and tested. For genuinely new V2 features with no V1 counterpart, retain explicit future-ready placeholder modules. Do not invent live records or enable incomplete actions.

## Current checkpoints

- Company Directorate read foundation: PR #244, merged as `344bfcdd624858bf4dafedb064e7bf711cc60fe5`.
- Bureau read-only batch and website-only release-test fix: PR #245, merged as `9dc2464bafced7e49e22a4f8a2509ba96eb750ce`.
- These checkpoints provide infrastructure and data reads; they do not certify full V1 functionality for every page.

## Imperial Bureau

### Citizens & Authority

- [x] **Citizens Registry** (`bureau/user-management`) — Finished, confirmed by the user. Preserve the existing V2 implementation.
- [x] **Imperial Permissions** (`bureau/permissions`) — Finished, confirmed by the user. Preserve the existing V2 implementation.
- [x] **Honours & Seals** (`bureau/manual-seals`) — Finished, confirmed by the user. Preserve the existing V2 implementation.
- [x] **Seal Generator · V2.1** (`bureau/seal-generator`) — Approved V2.1 placeholder page finished, confirmed by the user. Later generator functionality is separate future work.
- [x] **Company Directorate** (`bureau/company-management`) — Alpha remake complete: registry, search, founder/CEO account lookup, registration and CEO appointment use verified API contracts. Company-role extensions remain documented placeholders. Tested source rolled out as 7cb0b29; production mutations were not used for testing.
- [x] **Corporate Administration** (`bureau/company-management-v2`) — Alpha page complete for the available registry and founder/CEO read contracts. Missing corporate settings and additional officers remain placeholders documented in CP-V2-API-INTEGRATION.md.
- [x] **Corporate Audit** (`bureau/company-audit`) — Alpha audit register and CEO-change history complete for the available read contract. Compliance reporting remains a documented API-integration placeholder.

### Commerce & Kits

- [x] **Imperial Revenue** (`bureau/staff-bank`) — Existing Alpha overview and returned ledger verified live: 100,000 DM balance and 14 entries, with search/direction/sort controls. No bank mutation performed. Allocation controls remain explicitly unavailable without an API. PR #251 implementation; live verification 12 November.
- [x] **Kit Directorate** (`bureau/server-kits`) — New versioned server-studio editor, rarity register, colours/lore/piece names, draft/publication/withdraw/archive/restore operations and live catalogue. Contract tests validate all six operations against the production validator. Verified saved Legendary design revision 2 and price 2,000 DM; no live mutation submitted. PR #260.
- [x] **Kit Publications** (`bureau/kit-publishing`) — Same new server publication workspace verified through this entry point, showing the existing published Legendary revision. The existing API governs publication; separate immutable revision-history reporting has no API and is not invented. PR #260.
- [ ] **Claim Registry** (`bureau/kit-claims`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [x] **Exchange Authority** (`bureau/exchange-admin`) — Listing register with search/sort/pagination and permission-gated visibility controls. Live prices verified after fixing MySQL cast aliases: 21.01 and 1.00 DM. Public paused-market behavior tested; no live visibility toggle submitted. PRs #255/#258.
- [x] **Merchant Directorate** (`bureau/shop-admin`) — Native shop administration authenticated within the V2 frame; existing catalogue, order and payment controls retained. Verified live after synchronizing the approved static release. No catalogue or payment mutation submitted. PR #255.
- [x] **Item Registry** (`bureau/items`) — Permission-checked published catalogue, search/rarity filter, pagination and artwork/lore details. Eight real definitions verified live. Public armoury uses the same authored catalogue; its source integration restored. Definition editing and publication have no verified API and remain explicit unavailable tabs. PR #261.

### Community

- [x] **Imperial Newsroom** (`bureau/website-posts`) — New V2 editor and register on existing APIs; version-checked save, publish, archive and delete controls. Owner access and 15 existing articles verified live. Public portal news restored with original authors. PRs #250/#252/#253.
- [x] **Petition Office** (`bureau/staff-tickets`) — Existing native staff ticket desk integrated and verified signed in within V2; native workflow and records retained. PR #254.
- [x] **Tribunal** (`bureau/bans`) — Compact register, filters, case details, linked native appeals and confirmed-unban controls. Verified 194 live/retained records and case details; no production unban submitted. Public register restored. PR #253.
- [x] **Evidence Registry** (`bureau/ban-evidence`) — Scoped case selection, private retained history, downloads and existing idempotent evidence-upload API. Verified case linkage, permission-gated upload form and empty history; no production evidence submitted. PR #253.
- [x] **Forum Wardens** (`bureau/forum-admin`) — Existing native forum workspace integrated and verified within V2; exact-origin sizing handshake verified at 6,738 px without an inner scrollbar. PR #254.
- [x] **Campaign Directorate** (`bureau/quests-admin`) — V2 definition editor and encounter history on the existing quest engine API. Verified Buried Thunder revision 1 and its populated editor live. Optimistic revisions and explicit confirmation; no production quest mutation submitted. PR #257.
- [x] **Community Treasury** (`bureau/community-goals`) — Existing campaign creation and verified-total accounting rebuilt with explicit confirmation and permission checks. Live empty register and authorised fixed-goal form verified; no production goal, accounting total or reward release submitted. Public campaign endpoint verified. PR #261.
- [x] **Petition Administration** (`bureau/support-management`) — Existing native support administration integrated and verified signed in within V2. Native authorization remains authoritative. PR #254.

### Network

- [x] **Network Command** (`bureau/server-operations`) — Existing standalone server operator workspace embedded within V2. Seven live services and console controls verified for the owner; operator identities now survive username changes. Both explicit operator allowlist and original permissions remain enforced. No power or console mutation submitted. PRs #257/#259.
- [ ] **Hosting Command** (`bureau/hosting-control`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Development Approvals** (`bureau/dev-approvals`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.

## My Realm

### Identity

- [ ] **My Identity** (`realm/game`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Personal Records** (`realm/site-profile`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Account Security** (`realm/security`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Discord Link** (`realm/discord-link`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **My Inventory** (`realm/planetary-inventory`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.

### Communications

- [ ] **My Correspondence** (`realm/shared-inbox`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Petition Hall** (`realm/tickets`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Rewards & Seals** (`realm/rewards-codes`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.

### Adventures

- [ ] **Contracts & Quests** (`realm/quests`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Clans & Alliances** (`realm/clans`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Imperial Tailor** (`realm/kits-exchange`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Order of the Crysknife** (`realm/crysknife`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.

### Commerce

- [ ] **My Treasury** (`realm/personal-bank`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Transaction Ledger** (`realm/transactions`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Sales History** (`realm/sales-history`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Exchange Preferences** (`realm/exchange-settings`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Merchant Preferences** (`realm/shop-settings`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.

### Companies

- [ ] **My Companies** (`realm/companies`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Company Registry** (`realm/company-directory`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Establish a Company** (`realm/company-registration`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Corporate Records** (`realm/company-profile`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Company Officers** (`realm/company-members`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Corporate Treasury** (`realm/company-finance`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Corporate Authority** (`realm/company-permissions`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Pending Petitions** (`realm/company-applications`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.

## Imperial Post

### Correspondence

- [ ] **Incoming Dispatches** (`post/mail-inbox`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Compose Dispatch** (`post/mail-compose`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Sent Dispatches** (`post/mail-sent`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Draft Dispatches** (`post/mail-drafts`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Imperial Archives** (`post/mail-archive`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Discarded Dispatches** (`post/mail-trash`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.

### Channels

- [ ] **Internal Dispatches** (`post/shared-inbox`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **External Mail** (`post/webmail`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Address Book** (`post/mail-contacts`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Correspondence Settings** (`post/mail-settings`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Postmaster Administration** (`post/mail-admin`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.

## Imperial Postbank

### Accounts

- [ ] **Treasury Overview** (`bank/bank-overview`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **My Accounts** (`bank/personal-bank`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Transfer Solari** (`bank/bank-transfers`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Account Ledger** (`bank/bank-statements`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Transfer History** (`bank/bank-history`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Beneficiaries** (`bank/bank-beneficiaries`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.

### Credit

- [ ] **Credit Applications** (`bank/loan-centre`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **My Loans** (`bank/bank-loans`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Credit Directorate** (`bank/loan-administration`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.

### Administration

- [ ] **Bank Dashboard** (`bank/bank-dashboard`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Imperial Revenue** (`bank/staff-bank`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Corporate Accounts** (`bank/company-finance`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Treasury Audit** (`bank/bank-audit`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.

## CHOAM Exchange

### Markets

- [ ] **Market Overview** (`market/stock-overview`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Listed Enterprises** (`market/stock-listings`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Market Prices** (`market/stock-quotes`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **My Holdings** (`market/stock-portfolio`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Trading Floor** (`market/stock-orders`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Trade Ledger** (`market/stock-trades`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Watchlist** (`market/stock-watchlist`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.

### Enterprises

- [ ] **My Companies** (`market/companies`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Company Registry** (`market/company-directory`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Corporate Profiles** (`market/company-profile`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Listing Applications** (`market/stock-ipo`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Dividends** (`market/stock-dividends`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.

### Oversight

- [ ] **Market Authority** (`market/stock-admin`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Market Surveillance** (`market/stock-surveillance`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.

## DuneForge

### Development

- [ ] **Forge Overview** (`forge/dev-panel`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Work Orders** (`forge/dev-queue`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Review Chamber** (`forge/dev-approvals`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Submit Blueprint** (`forge/dev-new`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Forge Archives** (`forge/dev-archive`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.

### Engineering

- [ ] **Build & CI Monitor** (`forge/dev-builds`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Release Ledger** (`forge/dev-releases`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **API Reference** (`forge/dev-api`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.
- [ ] **Change Audit** (`forge/dev-audit`) — To do: assess V1 behavior, build new V2 components, connect or prepare APIs, test and publish.

