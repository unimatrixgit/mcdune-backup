# Owner password policy — 29 November 2026

Owner explicitly requested removal of website password restrictions after continued sign-in trouble. Supersedes the registration/change minimum retained by the previous sign-in fix.

Website sign-in, registration and password change now require a supplied non-empty password, without a password-specific minimum/maximum length or composition rule. Both public and CP forms match the API. Current-password verification, hashing, origin checks, rate limits, cookie security, roles and account records remain unchanged. Mailbox/provider credentials and separate bank-payment secrets are outside this website sign-in change.

Validation: 13 focused tests passed, including one-character and 300-character registration/change/login, invalid credentials, existing nine-character login on both origins, and actual form mode switching. No production credentials or accounts modified by tests. Publication evidence follows the canonical web build, not an ad hoc live patch.
