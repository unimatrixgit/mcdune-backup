# DMPaint

Standalone, self-hosted SVG-Edit 7.4.2 drawing service. User CP route:
`#realm/dmpaint`. Existing `#bureau/seal-generator` opens the same studio.

All registered, signed-in accounts can use clan/company design modes. Existing
`web.accounts.assign` permission additionally exposes seal/award design modes;
server checks also reject direct access to restricted modes. This tool draws
artwork; it does not issue honours, grant rights or modify organisation records.

Downloads: editable SVG and transparent PNG (up to 4096 by 4096). Open/import,
text, shapes, colour selection, layers and undo/redo come from the pinned editor.
Artwork is not automatically uploaded, stored centrally or applied to a clan.
Users download it and use the existing upload controls. Templates and any future
J.A.R.V.I.S. automation are outside this batch.

Vendor browser assets live in `control-panel/public/vendor/svg-edit` with the
upstream MIT licence and source/version reference. Tests, maps and duplicate IIFE
bundles are omitted. No new build dependency or external script CDN is needed.
The editor has its own restricted content policy and an embedded workspace.

The DMPaint palette icon was generated with the built-in image generator and
packaged at `control-panel/public/dmpaint/icon.png`; it also replaces the old
House colours illustration. Colour controls now sit below the image with equal
spacing. Prompt: original classic Paint-inspired palette and diagonal brush,
DuneRealms emerald and antique gold, sand-coloured palette, five paint colours,
Minecraft-inspired stepped details, transparent background, no lettering.

Validation: 19 focused access/menu/router tests; actual Chromium drawing and
SVG/PNG downloads; desktop/tablet editor and narrow House colours layout checked.
No domain-data mutation or database migration is included.
