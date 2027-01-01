# Security form correction — 29 November 2026

Owner could not type into the Current website password field. Source diagnosis: the password fieldset inherited busy/uncertain state from notification-email loading; an unrelated email failure disabled the whole password form with its error hidden on another tab.

Password fields now have their own operation state and are enabled as soon as the existing authenticated session is verified. Email requests, failures and uncertain email writes cannot disable password editing/submission. Signed-out visitors remain disabled; uncertain password writes still require reload rather than an automatic retry. No accounts, roles or passwords are changed by this frontend correction.

Validation: 15 focused tests passed, including stalled and failed email requests followed by successful password submission, signed-out gating, prior API password-policy tests and actual form-mode switching. Runtime publication must use the canonical web workflow.
