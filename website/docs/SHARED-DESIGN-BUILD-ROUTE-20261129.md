# Shared stylesheet publication correction — 29 November 2026

Live release c3d2b9e was deployed, but public CSS verification correctly refused completion: nginx's cookbook snippet contained an exact /realm-design.css alias to an older static snapshot. That override explains why fresh website builds could retain old shared menu styling on CP, Staff and public pages.

The canonical website build now emits its exact compiled shared CSS into dist/shared-chrome/realm-design.css. The guarded publish-shared-design-route.py updates only that verified legacy route to follow the active current release. Cookbook routes remain unchanged. A named legacy fallback preserves CSS when rolling back to an older release without the new artifact. The tool verifies active commit and compiled input bytes, defaults to a hashed plan, requires the same plan for apply, backs up the exact configuration and restores it if nginx validation or reload fails. No account, native application or plugin code is changed by route publication.

Validation and actual publication evidence must be recorded separately. Do not run the broader native presentation publisher for this single-route correction.
