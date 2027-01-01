# Staff Bureau structure — departments, seals and ticket awards

PR #198 retains **four primary staff departments**: Development (`development`), Operations (`operations`), Community & Moderation (`community_moderation`) and Administration (`administration`). Staff positions use these canonical keys. This is a shadow-only structure until Owner-approved migration.

## Existing ticket departments and seals (unchanged)

| Legacy ticket department | Existing award key | Staff Bureau reporting department |
| --- | --- | --- |
| Dev team | `dev` | Development |
| Network staff | `network-staff` | Operations |
| Support | `support` | Community & Moderation |
| Ban appeals | `ban-appeals` | Community & Moderation |
| Forum support | `forum-support` | Community & Moderation |
| Legal | `legal` | Administration |
| Sales | `sales` | Administration |

**Do not rename, delete, or recalculate the seven historic award keys.** An individual earns each legacy department seal after 25 verified ticket closures in that *specific* legacy department. Aggregated four-department counts are reporting-only: 24 Support + 24 Ban appeals must not award either seal, even though the combined Community & Moderation total is 48.

Only the verified closer counts, not the ticket assignee. The existing SQL event filter and ticket state verification remain the authority. Do not fabricate awards for unknown departments, and do not infer awards from a user's current Staff Bureau assignment.

## Staff Bureau department seals

Staff Bureau department membership/seals are separate from earned ticket-closure awards. Assign department artwork by canonical department key; never reuse the ticket-award key as a staff position identifier. Existing seal assets should be reused where suitable, and new artwork requires a separate asset review. Do not automatically assign any live staff accounts or grant permissions based on seals.

## Activation and regression gates

- [ ] Verify existing seal images and award display in CP and public profile.
- [ ] Verify ticket award counts against production-like historic data.
- [ ] Verify four-department aggregation does not change award eligibility.
- [ ] Owner approves any new department seal assets and account assignments.
- [ ] Complete full CI and live integration smoke tests before PR #198 merge.
