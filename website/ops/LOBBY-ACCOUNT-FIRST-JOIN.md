# Lobby first-join accounts

New authenticated Lobby players receive an ordinary website account linked to
their real Java or Floodgate UUID. The standalone Lobby plugin owns first-join
detection and player-only delivery; planets do not install it. Existing links
and passwords are retained. Historical unlinked identities need manual linking.
Website-name collisions use a deterministic UUID suffix, never account takeover.

The website skips the age question without inserting a declaration. It stores
`no_reply@dunerealms.com` as an unverified placeholder, never a verified mailbox.
Initial website sign-in still requires changing the generated password and
accepting the terms. The usual House selector remains the player's choice.

The central service provides a free `pb_start` current account (108), with no
monthly charge, through the existing basic-account provisioner. It then posts
exactly 1,000 DM starting funds from the existing capital issuer using a balanced
bank grant. Its immutable payment ID is derived from the verified Minecraft UUID;
retries, reconnects and replacement website identities cannot issue it again.
The account and two ledger entries commit in one bank transaction. A partial
receipt, changed recipient or blocked account requires review, not another grant.
Existing blocked accounts are not bypassed. It also readies the normal Rihla
identity and founding keys. A bank outage retains the exact website account and
request; the plugin retries without creating another user or changing a balance.

## Private protocol

`POST /internal/game/lobby-account` uses a dedicated Lobby bearer, not the shared
game bearer. Exact schema-1 provision fields are `action`, `requestId`, `uuid`,
`name`, `schema`; ack omits `name`. Client fields cannot choose an account ID,
role, House, email, age, bank plan or balance. The server fixes these defaults.

The plugin stores the original UUID/name/request before its first network call.
Only `created` contains the generated password. Retries with the original binding
return that same password until delivery acknowledgement, password change or
seven-day expiry. AES-GCM ciphertext is bound to the UUID/request and stored in
the private central database. Acknowledgement erases it. Expired or changed
credentials require recovery and are never silently reset. Responses and audit
records never log credentials. The player's client may retain its own received DM.

## Release

Both web and plugin changes require their exact canonical CI and normal merge.
Run `configure-lobby-account.py --source <commit>` from the independently verified
CI operations artifact (or immutable release) to inspect, then add `--apply` to
prepare private server configuration before promotion. It changes
only three Lobby-account environment settings. It does not restart the website.
Use the existing staged website promotion so schema creation and readiness happen
before the new plugin activates. Never put its generated private material in Git
or a public artifact.

Transfer the private token directly to `/etc/dunerealms/lobby-account.token` on
Lobby, mode 0600 owned by its service user. The encryption key remains web-only.
Use the plugin's Lobby-only installer and verify authenticated modern Velocity
forwarding, backend loopback binding, current source/artifact hashes and startup.
No retained JAR, resource pack, world or planet installation changes are required.
Use disposable protocol fixtures for credentials/bank tests; do not create real
players or payment transactions just for release checks.

This starting budget applies only to newly provisioned first-join accounts. It
does not top up existing player accounts or repeat prior one-off console grants.
