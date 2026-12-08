# Crop and seed handoff — 8 December 2026

Owner requested STOP and a Git handoff. No further live changes or deployment are authorized by this handoff.

## Installed release

- Plugins live/main: `8729405b77dabd48cf502ef2f47e51eff13e7aa0`.
- Website live/main: `a4d8af00a82eb9f42fe1425c9f406c857a22ca81`.
- Targeted four-module native CI 1689 / public 574 passed. Canonical artifact 15425.
- Immutable Java pack: https://www.dunerealms.com/downloads/DuneRealms-Network-8729405b77dabd48cf502ef2f47e51eff13e7aa0.zip
- Pack SHA256: `a1ad5a8a8b3209fdc5e372fb7551370fb1879353aeb3f7a9ec5f24a1fa0d052a`.
- Protected rollout completed: all six backends, clean saves/profile locks, inventory/XP/hydration unchanged, proxy reopened. No world reset.

## Confirmed seed-give bug

`ei give unimatrix999 lettuce_seeds 10` and `ei give unimatrix999 witloof_seeds 10` successfully deliver EI items, but those raw items lack `dunerealms:regional_food`. `RegionalCrops.crop` therefore returns null and allows vanilla wheat planting. Destroying those plants returns wheat seeds.

The canonical `RegionalCooking.item(id, "caladan")` factory adds the required metadata and was verified in the native fixture. The owner received replacement stacks of 10 each from that factory, with inventory readback confirming identity/origin/custom planting tags. Do not duplicate the grant blindly. There were no remaining raw EI seed stacks in the owner inventory when the repair was attempted.

## Unverified source checkpoint (NOT INSTALLED)

The `RegionalCrops.java` change in this checkpoint recognizes known EI seed identities with neither regional identity nor origin present, preserves preview/world checks, suppresses the vanilla wheat fallback, and leaves automated crop authentication unchanged.

Author reported Java source compilation/JAR build passed. The native regression fixture did NOT run: its compiler used JDK21 against Paper26.2 class version69; rerun with JDK25. This patch is unverified. Review the trust boundary and stamping policy before accepting it. No CI or deployment is claimed for this checkpoint.

## Remaining visual report

The owner supplied live screenshots after rollout showing bright green markings across farmland/path/ground and native-looking tall flowers/carrot-like crop forms. This contradicts the expected crop appearance and remains UNRESOLVED. Do not declare it fixed or assume stale client assets without inspecting the effective player pack and actual marked block state.

An isolated connected Java26.2 client did successfully load the exact release pack and render custom crop stages/upper forms, cabbage and native block panel without model rejection. Native proof does not settle the owner's actual live-client report. Bedrock placed crops intentionally still use native plant carriers.

## Evidence available on the shared Windows machine

`C:/Users/thoma/Documents/DuneRealms/release-evidence/ixian-harvesters-20261208/`

- `live-rollout-receipts.json`, `ROLLOUT_STATE.json`
- `canonical-15425/`, `independent-audit/canonical-15425-independent.json`
- `client-proof/canonical-15425-client/proof.json`
- `release-stage/canonical-pack-15425/` (composition, raw entries, native atlas proof)
- `independent-audit/seed-export/canonical-seed-command-args.tsv`
- `grant-owner-lettuce-witloof.py` and `repair-owner-seed-planting.py` (historical one-shot helpers; do not rerun without receipt/inventory inspection)

The native/source author chat is `01a22935-9f43-7b73-923b-cf433dc2ef3c`. It has stopped source and runtime work. No active source writer or pending rollout remains. The rollout heartbeat was deleted after completion.

Preserve the AGENTS protected inventory-save gate for any future coordinated restart or proxy-owned pack pin change. Compile/test only the changed modules. Wandering merchants remain deferred; do not resume them as part of this bug handoff.
