# GUI replacement acceptance and callback map

| Entry | New presentation | Existing authority |
| --- | --- | --- |
| Codex / drgui | HubMenu / SuppliedDocument | Existing codex item and command ownership |
| Travel | TravelMenu constellation | JarvisTranslator Guild quotes, House key/version, dispatch |
| Exchange | ExchangeMenu and native ServiceMenu | Central listing ID/version/price, receipt references, physical handoff |
| Clan / company | OrganisationChoiceMenu, ClanMenu, CompanyMenu | Exact membership ID and authority revision |
| Quest NPCs / quartermaster | ServiceMenu from original NPC callbacks | Original quest service, supply permit, reward claim |
| Missions / Mentat | MissionsMenu / MentatMenu | Existing central journal and native turn-in contacts |
| Spice | SpiceMenu and original NPC ServiceMenu | Existing Guild/Smuggler authority and settlement |
| War / deed | WarMenu and original service callbacks | Current roster/draft/objective permission checks |
| House / politics | HouseMenu / PoliticsMenu | Central allegiance version and decision funding authority |
| Equipment | EquipmentMenu | Authoritative refit quote and physical application |
| Bank / ATM | BankMenu / AtmMenu / TransferMenu | Existing Rihla APIs, denominations, transfer and redemption references |
| Administration, sellall, scoreboard | Existing handlers | Unchanged backend handlers |

The new Java renderer consumes the ZIP menu definitions and direct slot callbacks; it does not use old MenuDocument selected-card pages. Existing native service models are wrapped without replacing their callback implementations. Shared NativeMenus inventory entry points (including DuneNPC travel) also enter the replacement. Estate services retain the original claim/Home Block/deployment screens; website-only organisation functions link to their existing management pages. No new confirmation intermediary is added.

Local verification: 140 Java sources compile for release21 against cached Paper1.21.8 dependencies; 14 focused tests pass. Four resource-pack tests pass and validate item-card fonts/textures in the actual ZIP. Browser render fixtures are local design evidence only. Actual MCGUI0.8.6 rendering additionally passed15 menu families and152 direct action hitboxes, including long-page scrolling; runtime SHA-256 is pinned in the optional verifyMenuRenderer build task. Full exact-head CI and live NPC/function checks remain required before declaring deployment complete.

Known visual work remains: the supplied preview's bespoke illustrations are reference artwork, while the dedicated canvas currently implements the gold/emerald frame, themed scenes, direct card grid, travel constellation and journal/council/bank layouts. Do not describe this as pixel-identical preview parity or a live install.


Reproduce actual renderer verification through the build (the JAR stays private):

```sh
gradle -p DuneMenus verifyMenuRenderer -PmcguiRuntime=/verified/private/MCGUI-0.8.6.jar
```

The example path is a parameter, not a deployment location. This task checks the reviewed input hash and produces15 engine-rendered PNGs. Fixture entries are synthetic test data and never contact a game account or execute a purchase.

Local Java21 Gradle verification completed successfully using cached dependencies (`--offline`) after the local JDK trust store rejected online Maven TLS. `test jar verifyMenuRenderer` built the frontend and JARVIS dependency, ran their tests and rendered all15 families/152 hitboxes. Canonical CI uses Gradle9.2.1 and is reported separately by exact commit.

The build also ships the manifest-driven fleet installer and its tested rollback path. See FLEET-INSTALL.md. This is deployable tooling, not evidence that any host was changed.


The final pack acceptance supersedes intermediate gameplay ZIPs: use only the built DuneRealms-Menu-<source>.zip composite and MENU-PACK-ROLLOUT.md. Legacy world/artwork auto-offers are removed; the actual engine's external-mode readiness assumption is supplemented by an exact-pack SUCCESSFULLY_LOADED guard. Existing active hosts have no GUI runtimes installed yet; incoming first-party services and a hash-pinned private MCGUI prerequisite restore them. Source/backend implementation preservation does not claim those services were already installed live.
