# Existing-password sign-in correction

The owner reported being unable to sign in. The Citizen Passport screenshot
showed native browser validation requiring twelve characters for an existing
nine-character password. Both browser forms and the shared authentication API
incorrectly applied the new-password minimum to existing-password login.

Sign-in now accepts a nonempty existing password up to the existing 256-character
limit and verifies its unchanged stored hash. Registration and password changes
still require twelve characters. No password, account, role or session records
were reset or edited to make the correction.

Regression checks authenticate a seeded nine-character existing password through
both host origins, reject an incorrect password, preserve the stored hash/salt
and role, reject empty/oversized login input, and continue rejecting short new
passwords. Both actual form scripts are exercised across login/register mode
switches, including the Citizen Passport submission path. Ten targeted checks
passed locally. Publication must use the normal reviewed commit and canonical
CI; verify the live form constraints and serving revision afterward. No real
user credential was requested or used in testing.
