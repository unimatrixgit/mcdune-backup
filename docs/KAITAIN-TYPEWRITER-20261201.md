# Kaitain BasicExtension compatibility repair

The installed engine file is named Typewriter-0.8.0.jar but its actual descriptor is
0.9.0-beta-177. BasicExtension is actually 0.8.0, and the engine explicitly rejects
it. Consequently all 25 Navigator entries fail to load. Their blueprint IDs exist
in both extensions; rewriting or deleting the page would not fix the dependency.

This operation installs only the official BasicExtension from Modrinth version
728uFaZd, engineVersion 0.9.0-beta-177, verified against its published SHA-512
and the reviewed SHA-256. Source provenance and all exact pins are in
tools/kaitain-typewriter.json. No vendor binary is committed to Git.

The dedicated build validates declared class closure and downloads the unchanged
official asset. The installer refuses other roots, changed engine bytes, unknown
predecessors, missing blueprint implementations and dangling page triggers.
It retains the existing Navigator pages, staging, editor-off configuration and
all other JARs. It saves the small prior extension for rollback, stops Kaitain,
checks for drift before writing, atomically replaces the extension, then starts
Kaitain. It does not reset or copy any world/player data. A successful start
request is not readiness: verify fresh Paper Done, successful Basic loading,
25 loaded entries and absence of the old mismatch/missing-entry errors.

Tests cover exact-engine refusal, unknown page references, vendor drift,
wrong-target refusal, failed-start rollback and stale-plan no-write preservation.
No disposable Paper runtime or real transaction is required on a production host.
