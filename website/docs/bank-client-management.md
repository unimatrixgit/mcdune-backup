# Staff client products

Operations Dashboard → Clients & Accounts → View → Client product management.
Bank staff inspect current products, change eligible packages, and configure
Balance Guard using the same service rules as the customer workspace. A reason
and confirmation are required. Every write retains the actual staff authoriser;
retries bind that reason to the original request. Customer history, account
numbers and funds are retained. The adapter grants no payment capability to the
ordinary customer API.

`web.bank.staff.clients` permits customer, company and clan product edits.
Official house, political office and staff accounts require existing bank
management authority. Read-only bank staff remain read only. Current permissions
and session identity are checked again within the domain transaction.

Deployment: `scripts/enable-bank-client-management.mjs --actor=<pinned actor>`
plans a single additive Sales Officer policy change. Use `--apply` to apply it
after publication. Existing custom policy nodes are retained. Leads inherit the
Officer policy; bank managers already have access. No balances or products are
changed by this deployment script.

This batch does not activate automated fees, protection, payroll or compensation.
