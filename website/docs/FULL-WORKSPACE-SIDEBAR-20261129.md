# Full workspace left menus — 29 November 2026

Owner explicitly requires the complete left menu in Staff, User CP and Bank, including the right-hand sidebar, without a separate scrollbar. Do not reintroduce a viewport height cap or hide links. Scroll the main page.

The shared realm-design.css still contained a sticky sidebar with max-height:calc(100vh - 40px) and overflow:auto. Publishing the newer shared stylesheet reintroduced that stale source rule despite the earlier mobile-only correction in v2.css. Replace the rule itself with normal page flow, automatic height, no maximum height and visible overflow. No parallel sidebar implementation, menu items, permissions or navigation routes changed. AGENTS.md now records this product requirement.

Validation: full asset build and12 shared-chrome tests passed locally. A browser fixture loaded actual CP v2 CSS plus the exact generated shared stylesheet and80 links. At1280px sidebar clientHeight=scrollHeight=1147, overflow=visible,maxHeight=none,position=static; clicking final link scrolled the PAGE475px while sidebar scrollTop remained0. At390px height=scrollHeight=797; final link reachable with pageScroll88 and sidebarScroll0. Test fixture/server remain outside the product/repository and are not published.

Related completed publication: webc91a1a14f333541017514fcab6621024f8d11783 passedCI928/main929 and staged1856tests. Guarded built publisher changed only the verified cookbook /realm-design.css route to follow current/dist/shared-chrome/realm-design.css with a legacy rollback fallback. Route beforeSHA256cd271267991bf6778b866dde9a4bfb7fec431e2d6be6d63dbe5c3188ab0c7c42; after4fc45d536289c708f7649fe2fc44fb5e3aa517f59c4f95a22b7d575bec953da9. Backup:/home/dunerealms/backups/shared-design-route-c91a1a14f333541017514fcab6621024f8d11783/dunerealms-cookbook-e40883ba.conf. Actual servedCSS SHA256c68b897444c60d08e3fc054921587bc42a684bdfe0d7ef29a975dba3f81b38ca matched built bytes. Live Staff/CP menuLeft32 at1920verified. Portal/Staff/CP font all13pxCinzel; owner's font discrepancy was browser zoom and accepted, so fonts unchanged.

This sidebar correction remains subject to canonical CI and live verification; do not confuse the preceding route publication with deployment of this source change.

Owner clarified Bank menu too: the same normal-flow/no-cap/no-nested-scroll geometry now covers #sidebar-right as well as #sidebar. Existing side-specific padding and card artwork are preserved.
