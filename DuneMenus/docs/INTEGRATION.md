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

Local verification: 140 Java sources compile for release21 against cached Paper1.21.8 dependencies; 12 focused tests pass. Four resource-pack tests pass and validate item-card fonts/textures in the actual ZIP. Browser render fixtures are local design evidence only. Full CI, actual MCGUI renderer comparison and live NPC/function checks remain required before declaring deployment complete.

Known visual work remains: the supplied preview's bespoke illustrations are reference artwork, while the dedicated canvas currently implements the gold/emerald frame, themed scenes, direct card grid, travel constellation and journal/council/bank layouts. Do not describe this as pixel-identical preview parity or a live install.
