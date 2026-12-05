# Beta 1.0.2.0 — The Pillager Update: verified deployment

On29November2026 the reviewed Pillager package was installed and startup-verified on the lobby and all five planet backends. The paired central raid service is enabled and authenticated read-only polls return200/schema1/orders0 for all five canonical server keys. This establishes installation, startup and service readiness; no paid raid, combat, cash movement or connected-client acceptance was performed for these checks. The public Beta label is managed separately and is not claimed live by this record.

## Exact integrated source and build

- Plugins PR19: `02e07b87e56b589986bc86bf4183471af58f62fa`; required push CI55/API1049 and dedicated Pillager Build56/API1050/job1063 passed. Earlierc599/artifact7641 is superseded.
- Feature artifact7691:32,594,016delivered bytes, SHA256 `680ca776fad781c4a6582a3615a65cd59998271746c95d412baa8daa0d6dc450`. All23members/22checksum targets and7 committed helper bytes independently verified.
- Paired web PR630: `491ad06e19304b83e33bf13b4653f44232abbd73`, exact CI57/API1051/job1064 passed; canonical main CI939 passed and source promoted.
- Scoped storage-access follow-up PR631: `699c66f064b206bdb76c1552b9c61d23b49e1523`, exact CI58/API1055/job1068 passed; canonical main CI940 and built publication followed. Current central readiness records699c66.
- Normal fast-forward merges were used; no branch-protection bypass. This evidence change is documentation-only: do not deploy its artifact or rebuild/reinstall runtime to publish these facts.

Local Jarvis102/Terrain56 tests passed. Feature profile10passed with one explicit Windows archive-metadata skip; canonical Linux passed the literal GUI archive hash check. Pack dependency7, original installer10, rollback6, artwork3 and CI-policy5 checks passed. All7 actual generated native request types and their original input hash passed the paired central strict validator. Tests use synthetic financial fixtures, not production orders.

## Preserved behavior and reviewed package

DunerealmsGUI remains byte-identical at SHA256 `fb58d724d3421faea2e0600c197145f887a2ce6e016cec95621759cb855a179c`. Resource-only DuneMenus preserves73compiled classes and3223unrelated resources; only shovel art and version differ. Jarvis retains both actual public ABI variants (83classes/363members), and77 existing implementations are byte-pinned, including ExchangeInventory SQL/transactions and native home NPCs. The latent Citizens lifecycle migration is excluded. Terrain retains28classes/116members plus the bounded provenance API. Core, Essentials, other plugins and their ownership/modes are preserved; no world reset occurred.

Actual all-five-planet MF and WorldGuard inputs matched the reviewed private hashes. No vendor JAR was put in source or the public artifact. A public ABI match alone was not treated as proof of database compatibility: actual old/new bytecode and SQL constants were audited before selecting the final candidate.

Final JAR SHA256 values are in [artifact-verification.json](evidence/pillager-20261129/artifact-verification.json). Installation used only the reviewed `pillager-preserve-economy` profile and receipt-backed tools. Rollback preserves journals; replacing JARs alone neither drains outcomes nor refunds accepted bank orders. Recovery remains the central original-payment flow.

## Immutable pack publication

The built publisher published [the02e07b87pack](https://www.dunerealms.com/downloads/DuneRealms-Resources-02e07b87e56b589986bc86bf4183471af58f62fa.zip):21,114,788bytes, SHA256 `634d05a16c5445051fe4d1abf8b4f9be4bdf9b66b006504b6eb87f29f8c939f4`, SHA1 `53619864e75ef649a10f813563aa51a5fb70d0c5`. All backends use the same required pack and fixed UUID `c24c7cf5-a292-539d-971f-a96d8b838162`. Nginx backup: `/etc/nginx/snippets/dunerealms-gui-download-v3.conf.before-menu-20261129T154601.454874Z`.

## Fleet verification

Times below are Europe/Brussels (UTC+1); raw JSON/receipt timestamps remain UTC. Every backend verified two managed config hashes, all four pack pins, every non-pack properties semantic field, selected incoming hashes and every retained JAR hash plus UID/GID/mode. Whole server.properties byte equality is not asserted because Paper rewrites its timestamp.

| Backend | Paper Done, Brussels | Incoming hashes | Retained hashes and metadata | Startup errors |
| --- | --- | ---: | ---: | ---: |
| lobby | 16:48:55 | 2 | 27 | 2 |
| arrakis | 16:52:06 | 4 | 25 | 0 |
| caladan | 17:10:37 | 3 | 28 | 0 |
| giedi_prime | 17:10:39 | 3 | 26 | 0 |
| kaitain | 17:10:45 | 3 | 28 | 25 |
| sigma_draconis_iv | 17:10:48 | 3 | 28 | 0 |

Lobby received resource-only Menus and identical GUI/pins. Planets additionally received Jarvis; only Arrakis received provenance Terrain. Lobby's two JARVIS native-food/brewing errors are the previously established baseline. Kaitain's25Typewriter missing-entry errors match prior startup logs (normalized signatures identical, zero new errors). Other planets report zero startup errors. No raid/mining initialization failures were recorded.

Receipts:

- Lobby: `/opt/dunerealms/backups/pillager-02e07b8/20261129T154722.676972Z/lobby/receipt.json`.
- Arrakis: `/opt/dunerealms/backups/pillager-02e07b8/20261129T155139.602170Z/arrakis/receipt.json`.
- Remaining four: `/opt/dunerealms/backups/pillager-02e07b8/20261129T160950.645141Z/{caladan,giedi_prime,kaitain,sigma_draconis_iv}/receipt.json`.

Direct sanitized records: [lobby](evidence/pillager-20261129/lobby-canary-verification.json), [Arrakis](evidence/pillager-20261129/arrakis-canary-verification.json), [remaining planets](evidence/pillager-20261129/remaining-planets-verification.json).

## Central readiness and storage correction

Initial authenticated raid poll failed503 after activation because the existing application identity lacked access to nine original war/calendar/event tables. All tables existed and were InnoDB. The original atomic-bank readiness guard correctly failed closed; no shadow bank connection, separate payment commit, fabricated order or weakened guard was used. Expansion was held at the two canaries.

The reviewed built699c66helper granted only SELECT/INSERT/UPDATE on the fixed nine original war tables to the existing service identity, with private before/after grant backup `/root/dunerealms-pillager-access-backups/2026-11-29T16-05-55-886Z`. The earlier activation/configuration backup is `/root/dunerealms-pillager-configuration-backups/2026-11-29T15-51-11-610Z`. No account creation, game-role change, balance change or ledger permission expansion was performed. GRANT is not transactional: the private grant records support recovery, not a claimed automatic atomic rollback.

The helper readiness adapter rejects non-SELECT queries and transactions. Actual authenticated read-only polls now return HTTP200/ok/schema1/orders0 for `arrakis`, `caladan`, `giedi-prime`, `kaitain`, `sigma-draconis-iv`; `giedi-prime` and `sigma-draconis-iv` use canonical hyphens, not filesystem underscores. See [central-readiness.json](evidence/pillager-20261129/central-readiness.json). Only after this passed did the remaining four installations proceed.

## Acceptance limits and backup provenance

No real paid ordering/refund, combat loot, quest XP, raid-to-war gameplay, cash movement, claim mutation, client skin UV or all-menu callback acceptance is claimed. Startup and empty authenticated polling do not prove those player flows. No monitoring timer was created by this work.

The owner-required finished backup preceded the feature PR: GitHub [serverplugins](https://github.com/unimatrixgit/serverplugins) retained all19DuneGit branches with main `3485eec4a16a7cb5e9c638843de468050ec8af28`; [duneweb](https://github.com/unimatrixgit/duneweb) retained all11branches with main `0097a856f7c3f006ac7dc7c8fb14bb146c75cfaf`. Fresh full clones, exact all-ref comparisons and fsck passed. The older backup repository/Claude branch were preserved. These are the pre-feature backup refs, not a claim the new feature has already been copied there.
