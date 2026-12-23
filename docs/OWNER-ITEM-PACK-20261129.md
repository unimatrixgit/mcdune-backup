# Owner-supplied vanilla item artwork integration

Input: DuneRealms-Vanilla-Items-Dune-2.zip, SHA25658ef5d8764cfb02fcfd155b5e32d3b898f42db5e3edcca8f1c175cb2113f053d.654 changed item texture entries are pinned by inputs.json. Only assets/minecraft/textures/item is permitted. The separate client-only layer loads after baseline vanilla art and before authoritative custom layers.

All existing runtime JARs and embedded GUI icons remain unchanged; the GUI intentionally retains its accepted cached artwork. No Crysknife, Echest, Exchange or cancelled stone changes are included. Existing custom items, jerboa entity/items/models, item atlas registration, font files and MCGUI transport retain exact deployed02e bytes. The complete baseline pack entry hashes are checked during the existing full-pack regression, with only654 approved item textures and generated pack metadata allowed to differ.

![Selected supplied item artwork](owner-items-preview.png)

This is supplied procedural artwork, not in-client acceptance. Redrawn silhouettes and alpha are intentional on these item sprites; excluded tint layers and animation direction frames remain unchanged. No client animation/visual success is claimed from parsing or preview alone. Publication uses a built immutable URL/hash and the existing guarded pack/config rollout, selecting byte-identical GUI where required. Do not deploy rebuilt backend JARs from the normal build artifact for this pack-only change.
