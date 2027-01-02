# Menu polish and Exchange command parity

Objective: preserve the accepted fast full-screen menu design while containing text, improving artwork and making the public Exchange command use the already working native Exchange flow.

## Scope

- DuneMenus 2.0.2: bounded compact summaries and titles; price/stock/seller stay visible in summaries and an optional Details control opens one selected full-lore panel above the grid without executing the purchase, without adding a confirmation action. Private-use inventory glyphs and legacy formatting codes are removed from display text. House-adviser wording avoids assigning every adviser the Mentat profession. Council actions use a balanced grid; the Your House arrow is an ordinary action rather than a paging control.
- Local illustrated website logo, proportionally contained and centred in the header brand area. Item icons and semantic fallbacks are horizontally centred in small framed wells. Canonical PNG SHA256 267fe0d0b5adb4f2fb657d1d6827d030e7f837c94335d0a3643210b908f47931. Menu item icons resolve the actual ItemStack item_model to an existing central-pack flat texture. No quality/mark is inferred from a name. Ordinary native blocks with a verified same-ID block texture use that flat surface preview, not a native 3D render. Unsupported dynamic/complex models retain a semantic fallback; this is not a general 3D item renderer.
- Artwork is packaged from committed central inputs and unpacked at plugin startup. Model/image lookups are cached. There are no remote artwork requests on menu opening.
- GUI 1.1.36 routes /exchange, namespaced aliases, /drgui exchange and every DuneMenus Exchange entry (including Hub and Company) to the existing native ExchangeMenus.open path before the supplied-command interceptor. That is the same service used by the working GUI button and remains displayed by the fast ServiceMenu renderer.

No economy, bank, purchase reference, retry, payment, delivery, JARVIS, Core, Ess, quest or raider implementation changes. Existing native purchase selection and settlement behaviour remains unchanged. This change does not clear an uncertain earlier purchase or replay a transaction.

## Verification and release

Local DuneMenus and GUI tests pass. Pinned real MCGUI 0.8.6 renderer checks fifteen menu families and 152 original action hitboxes, including 28 long Exchange listings; text-bound checks include long titles/descriptions and full scroll pages. A separate actual-image fixture renders the central legendary axe texture with the illustrated logo and cleaned lore. These are offline fixtures, not real purchase or connected-client acceptance.

Canonical exact-head CI, manifest review and guarded frontend-only canary are still required. Select only DuneMenus and DunerealmsGUI incoming JARs; retain all working backend binaries and current resource-pack pin. Verify actual command/GUI parity and representative custom item icons in-game, without speculative payment tests.

Client-side coordinate/minimap overlays are outside this layout. No claim is made that server HTML can suppress a client mod HUD.
