# DuneRealms Staff Bureau — Approved Four-Department Staff Ladder

Status: design specification in PR #198. Shadow-only until Owner explicitly authorizes account migration. No existing roles, permissions or bank data are changed by this document.

## Fixed departments
- Development: plugins, website, APIs, code review, tests, release proposals.
- Operations: world monitoring, Minecraft servers, incidents, maintenance, backups.
- Community & Moderation: bans, appeals, support, forums, Discord and events.
- Administration: staff records, recruitment, policy, news, shop and financial oversight.

## Staff levels
Owner (100) > Network Director (90) > Department Head (70) > Senior Staff (50) > Staff (30) > Trainee (10) > Player (0). Each non-network staff member has exactly one primary department and one level. Cross-department privileges require explicit, expiring duty grants.

## Authorities
Owner: full registered permissions, protected from ordinary role changes. Director: cross-department coordination but no Owner-only actions. Department Head: their department's staff, assignments, promotion proposals and scoped operations. Senior: escalations and mentoring. Staff: routine authorized operations. Trainee: training and limited read-only tools.

Development Head manages development queue, code review and release proposals, but not automatic production deployment or secrets. Operations Head manages server status and maintenance, but destructive console commands and restores require separate operator approval. Community Head manages bans, appeals, tickets and moderation, with independent reviewers for escalated cases. Administration Head manages staff records, news, shop and financial oversight, but bank mutations require separate explicit authorization.

## Promotion policy
Trainee to Staff: 14 days and Head approval. Staff to Senior: 30 days and Head approval. Senior to Head: 60 days and Director approval. Head to Director: Owner appointment. Director to Owner: no ordinary promotion, Owner-only appointment. Tenure is eligibility, never automatic promotion. No self-approval. Every decision is audited; revocations and suspensions invalidate privileged sessions immediately.

## API and data model
Keep existing web.*, cp.* and dune.* permissions as server-side enforcement. Derive staff rights from department, level and explicit expiring duty grants. Never grant Owner access by username. Gameplay House, Emperor and VIP ranks remain independent.

Planned tables: staff_departments, staff_positions, staff_position_history, staff_promotion_requests, staff_duty_grants, staff_permission_policies, staff_audit_events. Use account ID as identity key. Planned endpoints: GET /api/v1/staff/me, /departments, /directory, /permissions, /audit; POST /api/v1/staff/promotions, /promotions/:id/approve, /promotions/:id/reject, /assignments; DELETE /api/v1/staff/assignments/:id. All write APIs require authentication, authorization, origin/CSRF validation, optimistic concurrency, transactions and audit events.

## Legacy role migration
owners -> Owner after verification; official_account -> service identity, never automatic human Owner; web_net_owner -> Owner candidate requiring review; web_net_admin/network_admin/web_network -> Director candidates; corestaff -> Head/Senior candidates; staff -> Staff candidate with department assignment; web_dev -> Development; web_support/web_forum/web_appeal/game_mod/game_support/game_appeal -> Community & Moderation; web_news/web_sales/web_legal -> Administration; game_admin/game_restoration -> Operations; game_quests -> manual Operations/Community review. No automatic promotion from legacy aliases.

## Safe rollout
1. Export current accounts, roles and permissions for Owner review.
2. Create schema and shadow policy evaluation without granting permissions.
3. Compare old versus proposed rights per account and API, highlighting increases, losses and ambiguities.
4. Owner approves mappings and activation; use a feature flag and invalidate affected sessions.
5. Roll out Staff Bureau directory, promotion requests, department dashboards and audits.
6. Retire flexible legacy rank editing only after regression tests and confirmed parity.

Acceptance tests: Owner protected; ordinary user denied staff rights; no self-promotion; Head restricted to own department; duty grants expire; revocation immediate; Bank, Bans, Appeals, News, Worlds Online and gameplay permissions preserved.

**Merging PR #198 does not activate the new staff ladder.**
