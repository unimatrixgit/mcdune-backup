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
        self.assertEqual(seed_textures, {f"{name}_seeds" for name in (*crop.SEED_CROPS, *crop.COMPACT, "white_grapes")})
        self.assertFalse(any("/models/item/" in p for p in files))
        self.assertEqual({p for p in files if "/textures/item/" in p},
                         {f"assets/dunerealms/textures/item/cooking/{name}.png" for name in seed_textures})

    def test_common_crops_stems_and_berry_bushes_stay_vanilla(self):
        files = self.build()
        states = {Path(p).stem for p in files if "/blockstates/" in p}
        self.assertEqual(states, {"tripwire"})
        self.assertFalse(any("/items/" in p for p in files))

    def test_every_crop_owns_unattached_tripwire_states_and_real_tripwire_keeps_vanilla_models(self):
        self.build()
        variants = json.loads((self.output / crop.STATE_ROOT / "tripwire.json").read_text())["variants"]
        self.assertEqual(len(variants), 128)
        spec = json.loads(crop.SPEC.read_text())
        models = [m for entry in spec["crops"] for m in entry["models"]]
        self.assertEqual(len(models), 61)
        custom = {key: v["model"] for key, v in variants.items() if not v["model"].startswith("minecraft:block/tripwire")}
        self.assertEqual(len(custom), 61)
        for key in custom:
            self.assertIn("attached=false", key)
        # State code 0 is the plain tripwire: no faces, not powered, not disarmed.
        plain = "attached=false,disarmed=false,east=false,north=false,powered=false,south=false,west=false"
        self.assertTrue(variants[plain]["model"].startswith("minecraft:block/tripwire_"))
        self.assertEqual([custom[key] for key in sorted(custom, key=self.code)], models)
        for key, variant in variants.items():
            if "attached=true" in key:
                self.assertTrue(variant["model"].startswith("minecraft:block/tripwire_attached_"), key)

    @staticmethod
    def code(key):
        props = dict(part.split("=") for part in key.split(","))
        return (int(props["north"] == "true") | 2 * (props["east"] == "true") | 4 * (props["south"] == "true")
                | 8 * (props["west"] == "true") | 16 * (props["powered"] == "true") | 32 * (props["disarmed"] == "true"))

    def test_every_crop_model_exists_in_the_pack_or_the_game(self):
        files = self.build()
        repo = Path(__file__).resolve().parents[1] / "network/resource-pack/regional-crop-blocks/overlay"
        for entry in json.loads(crop.SPEC.read_text())["crops"]:
            for model in entry["models"]:
                namespace, name = model.split(":")
                if namespace == "minecraft":
                    continue
                path = f"assets/dunerealms/models/{name}.json"
                self.assertTrue(path in files or (repo / path).is_file(), model)

    def test_too_many_crop_states_fail_closed(self):
        spec = {"crops": [{"id": "x", "models": ["minecraft:block/dead_bush"] * 64}]}
        with self.assertRaisesRegex(ValueError, "Too many"):
            crop.tripwire_states(spec)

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
