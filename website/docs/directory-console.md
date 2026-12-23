# Central directory console

Imperial Bureau uses one account registry with Users and Staff views, a dashboard,
and a department/team tree. Existing account creation, assignment, permission and
audit services remain authoritative. The tree reuses Wunderbaum 0.15.0 (MIT),
upstream commit 905d65471e19f8dee8acc0504738b4a947870e9f. The bundled ESM and CSS
retain upstream copyright notices; the complete license is in
`wunderbaum-LICENSE.txt`. This is a web directory console, not Windows AD or LDAP.

The immutable person number is `DR-0001`, etc. Number 0001 is reserved for the
pinned primary owner account. Users retain their number when appointed to staff,
promoted, moved between teams, renamed or removed from staff. Numbers never grant
permissions. Official alternate identities and technical service exemptions do
not receive a second person number.

Registration and sign-in provision missing numbers. Staff appointment provisions
a missing number in the same transaction as the appointment. Existing human
accounts are backfilled by `scripts/rollout-directory-numbers.mjs --actor=UUID
--apply`; without `--apply` it only previews the number of eligible accounts.
