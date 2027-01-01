# Arrakis worm lifecycle

Only Arrakis runs this ecology. The retained Core is patched selectively; shared-profile storage, hydration, existing harvest receipts, fees and other gameplay remain unchanged.

- Blooms release up to ten sandtrout, subject to the existing loaded-maker safety limit (400).
- Sandtrout mature after one hour; Little Makers hatch after another six hours. Each has a persisted 20% survival decision, averaging two worms per ten. Failed or cancelled worm spawns leave a selected maker available to retry without granting spice.
- Juvenile worms begin at 25% size, grow for 14 days, become ancient during the last fifth of their 60-day lifespan, then leave another bloom. The birth time persists across restarts.
- Natural blooms occur only in newly populated chunks. Random spread uses 32-chunk spacing, eight-chunk separation and a one-in-five reduction, matching pillager-outpost placement scale. Sand, loaded chunks and the retained build-protection policy are still required. There is no periodic player-adjacent bloom timer and no retrofit of existing terrain.
- Blooms check at most 256 surface positions per tick and never load chunks. Protected regions, claims and positions outside the world border are excluded.
- Successful hatching may leave a marked raw-gold block. A confirmed uncancelled native break yields eight ordinary raw Melange through the existing quest-evidence path. Cancelled breaks and cancelled drops award nothing; pistons and explosions cannot detach the marked block from its provenance.
- Vibration on open sand attracts worms and may summon one after a warning. Sneaking, rock, Creative and Spectator are excluded. Existing timed spice regeneration remains disabled.

The two refined-smuggled spice texture fixes are cosmetic and independent of the raw Melange yield. Java pack and menu-cache updates append six assets; the Bedrock addition preserves existing packs and mappings.

## Release scope

Compile and test only `DuneRealms-minecraft-only` and `DuneRealmsGUI` using the dedicated workflow. The full plugin and historical resource-pack workflows are excluded for this branch and its exact fast-forward transition from main `8283330f61f8585c245492636c797316489e938f`. Later ordinary main changes retain their normal checks.

Install only the scoped Arrakis Core graft, cosmetic GUI policy, six-entry menu cache additions, additive Java pack and Bedrock mappings. A shared-pack pin change requires proxy closure, clean fleet saves, released native profile locks, exact hash verification and healthy backend startup before reopening the proxy. The requested Arrakis reset is a restart; world data is preserved.
