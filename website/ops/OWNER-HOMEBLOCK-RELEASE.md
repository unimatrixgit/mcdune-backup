# Owner Home Block release

Run only the committed helper from the exact reviewed immutable production release:

```
node ops/release-owner-homeblock.mjs --source=FULL_COMMIT --request-id=STABLE_UUID
node ops/release-owner-homeblock.mjs --source=FULL_COMMIT --request-id=STABLE_UUID --apply
```

The first call is read-only. Apply requires the existing protected Owner account and its one active owned clan, locks current authority, and uses the original staff Home Block key issue/consume service. No public endpoint, role grant, financial operation, schema initialisation or secret creation is added. The operation journal contains only its source, IDs and reviewed revision/hash; it is not a world/database backup. Reuse that same source and request ID after an uncertain outcome.

Release clears only the marker and records the prior estate snapshot in the immutable staff instruction. Native claim protection pauses while no marker is registered. The next ordinary in-game registration can place a fresh one-chunk estate without the relocation fee, but only when its current revision and full released snapshot hash match that consumed staff instruction. The purchased claim tier remains, so its capacity can be expanded again through the existing flow. Old geometry remains in the original instruction rather than continuing to protect the old site. Existing management, planet, overlapping-claim, war and paid-raid restrictions still apply. Subsequent moves require the usual relocation flow.

Verify the issued key/instruction receipt, marker removal, retained clan/member/tier records and native projection separately. Do not simulate a player's next placement or debit money to test this operation.
