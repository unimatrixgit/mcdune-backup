# Imperial raids (standalone mechanic) — untested in game

A clan orders a **Sardaukar raiding party** against a rival clan's registered Home Block.
The party is a diversion: it is allied to the ordering clan, attacks everyone else (players only),
and cannot damage blocks. Looting is ordinary player behaviour.

## Flow
`/clanraid order <clan>` -> notice to the target clan (default 10 min, countdown at 5 m / 1 m / 10 s) ->
banner-captain party spawns 14-18 blocks around the Home Block with horn + lightning ->
ends after the duration (default 15 min), when the party is down, or 20 s after the captain dies
(captain drops the reward). `/clanraid status`, `/clanraid cancel` (staff).

## Rules
* Raiders never target or hurt members of the ordering clan (target + damage events, incl. crossbow bolts).
* Raiders only target players; no block changes or explosion damage.
* A clan that was raided may raid its raider back once within 24 h without its own cooldown (a retaliation grants nothing back).
* Fee (not charged by this build): 25,000 DM to taxes, +5,000 for each sequential retaliation (`raid.base-fee`, `raid.fee-step`).
  Retaliation chains may loop; each link bypasses both cooldowns and the chain resets if the raided clan waits more than 24 h.
* War trigger: `ImperialRaidStartEvent.warThresholdReached()` is true on the 3rd retaliation in a row (`raid.war-after-retaliations`,
  0 disables). **This build only fires the event and logs; it does not declare a war** — that needs a war-declaration action in
  the website/JARVIS war service (masterkey catalogue entry + adapter) that this event can call.
* Per-ordering-clan cooldown (24 h), per-target protection (6 h), one raid per target at a time,
  optional minimum defenders online, party size = base + defenders online, capped.
* Cooldowns persist in `imperial-raids.yml`; raiders are non-persistent and vanish on restart.
* `ImperialRaidStartEvent` fires on spawn, so a war/reputation hook can listen later.

## Config (JarvisConnector config.yml, all optional)
`raid.notice-seconds`, `raid.duration-seconds`, `raid.orderer-cooldown-seconds`, `raid.target-cooldown-seconds`,
`raid.min-defenders-online`, `raid.base-raiders`, `raid.raiders-per-defender`, `raid.max-raiders`,
`raid.reward` (list like `GOLD_INGOT:8`), `worldguard.open-containers` (default true).

## Containers
`NativeWorldGuard` now sets WorldGuard flag `chest-access: allow` on every projected estate region, so containers
are open to everyone while building stays member-only. Turn off with `worldguard.open-containers: false`.
Existing regions pick it up on the next JARVIS projection.

## Not done / assumptions (verify)
* **No fee is charged.** The DM fee belongs to the banked clan decision (masterkey catalogue entry + adapter),
  which is not part of this patch. The command is permission-gated (`dunerealms.raid.order`, op by default) until then.
* MedievalFactions calls used by reflection that existing code does not already use: `getFactions`, `getHome` position
  getters (`getWorldId/getX/getY/getZ`). Check against MF 11.1.0.
* Sardaukar look = central-pack illager skins (global override of vindicator/pillager textures).
* Not compiled against Paper here; CI is the first compile. Nothing was run in game.
