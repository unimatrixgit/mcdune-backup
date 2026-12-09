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
                    if not value.rsplit("/", 1)[1].startswith(("witloof_", "brussels_sprouts_")) and not value.endswith(("_leaves", "_wood")):
                        self.assertEqual(texture.read_bytes(), self.png)
        atlas = json.loads((self.output / crop.BLOCK_ATLAS).read_text())
        self.assertEqual(len(atlas["sources"]), 32)
        self.assertTrue(all(source["resource"].startswith("dunerealms:block/crops/") for source in atlas["sources"]))

    def test_inventory_pixels_unchanged_and_placed_copy_exact(self):
        before = {p.relative_to(self.assets):p.read_bytes() for p in self.assets.rglob("*.png")}
        files = self.build()
        self.assertEqual(before, {p.relative_to(self.assets):p.read_bytes() for p in self.assets.rglob("*.png")})
        block_textures = [p for p in files if "/textures/block/" in p and p.endswith(".png")]
        seed_textures = {Path(p).stem for p in files if "/textures/item/cooking/" in p and p.endswith(".png")}
        self.assertEqual(len(block_textures), 32)
        self.assertEqual(seed_textures, {f"{name}_seeds" for name in (*crop.CARRIERS, *crop.COMPACT, "white_grapes")})
        self.assertFalse(any("/models/item/" in p for p in files))
        self.assertEqual({p for p in files if "/textures/item/" in p},
                         {f"assets/dunerealms/textures/item/cooking/{name}.png" for name in seed_textures})

    def test_common_crops_and_berry_bushes_stay_vanilla(self):
        files = self.build()
        states = {Path(p).stem for p in files if "/blockstates/" in p}
        self.assertEqual(states, {"pitcher_crop", "tripwire",
                                  "mangrove_propagule", "torchflower_crop", "acacia_sapling"})
        for common in ("wheat", "carrots", "potatoes", "beetroots", "sweet_berry_bush", "pumpkin_stem", "melon_stem", "attached_pumpkin_stem", "attached_melon_stem"):
            self.assertNotIn(common, states)
        self.assertFalse(any("/items/" in p for p in files))

    def test_only_reserved_tripwire_states_show_the_five_compact_crop_phases(self):
        files = self.build()
        variants = json.loads((self.output / crop.STATE_ROOT / "tripwire.json").read_text())["variants"]
        self.assertEqual(len(variants), 64)
        custom = set()
        for key, variant in variants.items():
            name = variant["model"]
            if name.startswith("minecraft:block/tripwire_"):
                continue
            self.assertIn("attached=false", key)
            self.assertIn("disarmed=true", key)
            self.assertIn(f"{crop.MODEL_ROOT}/{name.split('/')[-1]}.json", files)
            custom.add(name)
        self.assertEqual(custom, {f"dunerealms:block/crops/{species}_compact_{age}"
                                  for species in crop.COMPACT for age in range(crop.COMPACT_LEVELS)})

    def test_every_block_state_covers_every_growth_value_and_points_at_a_real_model(self):
        files = self.build()
        for crop_id, (block, prop, maximum) in crop.CARRIERS.items():
            variants = json.loads((self.output / crop.STATE_ROOT / (block + ".json")).read_text())["variants"]
            if block == "pitcher_crop":
                expected = {f"age={a},half={h}" for a in range(maximum + 1) for h in ("lower", "upper")}
            elif block == "mangrove_propagule":
                expected = {f"age={a},hanging={h},stage={s},waterlogged={w}" for a in range(maximum + 1)
                            for h in ("false", "true") for s in (0, 1) for w in ("false", "true")}
            else:
                expected = {f"{prop}={a}" for a in range(maximum + 1)}
            self.assertEqual(set(variants), expected, block)
            if block == "mangrove_propagule":
                for age in range(maximum + 1):
                    prefix = f"age={age},hanging=true,stage="
                    self.assertIn("/white_grapes_", variants[prefix + "1,waterlogged=false"]["model"])
                    self.assertIn("/witloof_", variants[prefix + "0,waterlogged=false"]["model"])
            for variant in variants.values():
                name = variant["model"].split("/")[-1]
                self.assertIn(f"{crop.MODEL_ROOT}/{name}.json", files, (block, name))

    def test_tall_models_stay_inside_the_model_limits_and_ripe_is_the_last_value(self):
        self.build()
        for path in (self.output / crop.MODEL_ROOT).glob("*_tall_*.json"):
            for element in json.loads(path.read_text())["elements"]:
                self.assertTrue(all(-16 <= v <= 32 for v in element["from"] + element["to"]), path)
        self.assertEqual(crop.model_for("witloof", 4, 4), "witloof_3")
        self.assertEqual(crop.model_for("witloof", 3, 4), "witloof_2")
        self.assertEqual(crop.model_for("lettuce", 0, 1), "lettuce_0")
        self.assertEqual(crop.model_for("lettuce", 1, 1), "lettuce_3")
        self.assertEqual(crop.model_for("cabbage", 1, 1), "cabbage_3")
        self.assertEqual(crop.model_for("white_grapes", 3, 3), "white_grapes_tall_3")
        self.assertEqual(crop.model_for("white_grapes", 2, 3), "white_grapes_tall_2")
        self.assertEqual(crop.model_for("red_grapes", 3, 4), "red_grapes_tall_2")
        self.assertEqual(crop.model_for("red_grapes", 4, 4), "red_grapes_tall_3")
        self.assertEqual(crop.model_for("red_grapes", 4, 4, upper=True), "empty")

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
