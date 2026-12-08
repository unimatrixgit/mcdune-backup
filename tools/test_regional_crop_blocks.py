import base64
import json
from pathlib import Path
import tempfile
import unittest

import build_regional_crop_blocks as crop


class CropBlockAtlasTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.root = Path(self.temp.name)
        self.assets = self.root / "reviewed"
        self.png = base64.b64decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVQIHWP4z8DwHwAFgAI/ScLbtAAAAABJRU5ErkJggg==")
        for name in [f"item/crops/{kind}_{age}" for kind in crop.CROPS for age in range(4)] + ["item/cooking/witloof"]:
            path = self.assets / f"assets/dunerealms/textures/{name}.png"
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(self.png)
        self.client = None
        self.output = self.root / "overlay"

    def tearDown(self):
        self.temp.cleanup()

    def build(self):
        return crop.build(self.client, self.output, [self.assets])

    def test_all_placed_crop_sprites_have_distinct_block_identity(self):
        self.build()
        for path in (self.output / crop.MODEL_ROOT).glob("*.json"):
            model = json.loads(path.read_text())
            for value in model.get("textures", {}).values():
                self.assertFalse(value.startswith("dunerealms:item/"), (path, value))
                if value.startswith("dunerealms:block/crops/"):
                    texture = self.output / ("assets/dunerealms/textures/" + value.split(":",1)[1] + ".png")
                    self.assertTrue(texture.read_bytes().startswith(b"\x89PNG"))
                    if not value.rsplit("/", 1)[1].startswith(("witloof_", "brussels_sprouts_")):
                        self.assertEqual(texture.read_bytes(), self.png)
        atlas = json.loads((self.output / crop.BLOCK_ATLAS).read_text())
        self.assertEqual(len(atlas["sources"]), 28)
        self.assertTrue(all(source["resource"].startswith("dunerealms:block/crops/") for source in atlas["sources"]))

    def test_inventory_pixels_unchanged_and_placed_copy_exact(self):
        before = {p.relative_to(self.assets):p.read_bytes() for p in self.assets.rglob("*.png")}
        files = self.build()
        self.assertEqual(before, {p.relative_to(self.assets):p.read_bytes() for p in self.assets.rglob("*.png")})
        self.assertEqual(len([p for p in files if p.endswith(".png")]), 28)
        self.assertFalse(any("/models/item/" in p or "/textures/item/" in p for p in files))

    def test_no_vanilla_block_state_is_replaced(self):
        files = self.build()
        self.assertFalse(any("/blockstates/" in path for path in files))

    def test_every_model_has_an_item_definition_and_atlas_entry(self):
        files = self.build()
        models = {Path(p).stem for p in files if p.startswith(crop.MODEL_ROOT + "/")}
        items = {Path(p).stem for p in files if p.startswith(crop.ITEM_ROOT + "/")}
        self.assertEqual(models, items)
        for name in items:
            definition = json.loads((self.output / crop.ITEM_ROOT / (name + ".json")).read_text())
            self.assertEqual(definition, {"model": {"type": "minecraft:model", "model": "dunerealms:block/crops/" + name}})
        self.assertEqual(json.loads((self.output / crop.ITEM_ATLAS).read_text()),
                         json.loads((self.output / crop.BLOCK_ATLAS).read_text()))

    def test_missing_or_conflicting_reviewed_pixels_fail_closed(self):
        path=self.assets/"assets/dunerealms/textures/item/crops/tomato_0.png"
        path.unlink()
        with self.assertRaisesRegex(ValueError,"Missing or conflicting"):
            self.build()
        path.write_bytes(self.png)
        other=self.root/"other";duplicate=other/path.relative_to(self.assets)
        duplicate.parent.mkdir(parents=True);duplicate.write_bytes(self.png+b"different")
        with self.assertRaisesRegex(ValueError,"Missing or conflicting"):
            crop.build(self.client,self.output,[self.assets,other])

    def test_rebuild_is_deterministic(self):
        self.build()
        first={p.relative_to(self.output):p.read_bytes() for p in self.output.rglob("*") if p.is_file()}
        self.build()
        self.assertEqual(first,{p.relative_to(self.output):p.read_bytes() for p in self.output.rglob("*") if p.is_file()})


if __name__ == "__main__":
    unittest.main()
