# Dune building materials

161 vanilla texture replacements at 256 × 256: glass and glass-pane edges (35), wool (16), concrete (16), plain/dyed terracotta (17), glazed terracotta (16), and recognizable logs/stripped logs/planks/bamboo (61).

The ten source atlases were authored using the built-in image generation tool. Prompt set: realistic fine woven wool; matte pigmented architectural concrete; mineral kiln-fired clay; broad geometric Dune palace ceramic inlay; transparent fine metal-edged desert glass; distinctive species bark and growth rings with matching heartwood; species-matched planks. The standard 16 dye colours remain recognizable. Wood uses honey oak, dark spruce, papery white birch, salmon jungle, silver/orange acacia, walnut dark oak, red mangrove, pink cherry, pale silver oak, crimson plum, warped teal and golden bamboo.

`tools/export_building_materials.py` mechanically crops the authored atlas cells, exports native 256px RGBA tiles, normalizes opaque/cutout/translucent material alpha for Minecraft, and maps the narrow pane-edge sprites to native UVs. `textures.json` pins every exported byte and authored source image. `tools/building_materials.py build` packages those reviewed exports using only the standard library.

The material pack contains vanilla textures only: no fonts, HUD, GUI models, gameplay definitions or shaders. Its distinct pack UUID is delivered by the Lobby **after** verification that the unchanged proxy-owned network pack is loaded. It never replaces or removes that foundation. The scoped Lobby GUI overlay adds one class and one startup call; other backends and the proxy are not changed. Bedrock continues using its current proxy-delivered pack.
