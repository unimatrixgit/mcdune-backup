# Separate instant-payment secret

Account Security lets a user configure a separate secret and their own threshold
(default 5,000 DM). An instant instruction above that threshold needs the secret.
The default unconfigured state requires setup for such payments; Standard
processing stays available. This is a per-instruction control, not a second
authentication factor or a cumulative spending limit.

Initial setup verifies the current website password. After setup, changing the
secret, changing the threshold or disabling protection also requires the current
payment secret. A website session or password reset cannot clear it. There is no
self-service forgotten-secret bypass; Standard payments and Support remain
available. New secrets must differ from the website password.

Secrets use independent salts and scrypt hashes. Plaintext does not enter orders,
audits, local storage or settings responses. Five incorrect secret attempts cause
a 15-minute lock; counters commit independently of a rejected financial posting.
An internal proof is checked against the locked settings version inside the
payment transaction so changing settings invalidates an in-flight instruction.
The secret is excluded from the payment idempotency fingerprint.

Staff treasury and tax postings use their existing authorised posting paths and
do not acquire a user payment-secret prompt. A staff member using the ordinary
user transfer form follows the same personal security settings as any user.

The wire-transfer beneficiary dropdown contains only active receivable accounts
covered by the user's ownership or account-specific viewing mandate, plus the
search option. Broad bank-inspection rights do not populate that dropdown with
other clients' accounts. Outgoing accounts still require debit authority.

Beneficiary search includes every account the caller may pay, including the
Big Four's permitted treasury/system targets, while P&O remains excluded.
Search matches holder names, account names, partial/formatted account numbers
and the caller's own saved-beneficiary labels. Results are paged in groups of
25; eligibility is applied before pagination, and no balances or client IDs
are returned. Choosing a search result never grants debit rights.
