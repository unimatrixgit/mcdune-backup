import base64
import itertools
import json
from pathlib import Path
import tempfile
import unittest
from zipfile import ZipFile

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
        self.native = {}
        for attached, east, north, south, west in itertools.product((False, True), repeat=5):
            state = dict(attached=attached, east=east, north=north, south=south, west=west)
            key = ",".join(f"{key}={str(value).lower()}" for key,value in state.items())
            self.native[key] = {"model": "minecraft:block/tripwire_native_fixture", "y": 90 if east else 0}
        self.client = self.root / "native-client.zip"
        with ZipFile(self.client, "w") as archive:
            archive.writestr(crop.STATE_PATH, json.dumps({"variants": self.native}))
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
                    self.assertEqual(texture.read_bytes(), self.png)
        atlas = json.loads((self.output / crop.BLOCK_ATLAS).read_text())
        self.assertEqual(len(atlas["sources"]), 21)
        self.assertTrue(all(source["resource"].startswith("dunerealms:block/crops/") for source in atlas["sources"]))

    def test_inventory_pixels_unchanged_and_placed_copy_exact(self):
        before = {p.relative_to(self.assets):p.read_bytes() for p in self.assets.rglob("*.png")}
        files = self.build()
        self.assertEqual(before, {p.relative_to(self.assets):p.read_bytes() for p in self.assets.rglob("*.png")})
        self.assertEqual(len([p for p in files if p.endswith(".png")]), 21)
        self.assertFalse(any("/items/" in p or "/models/item/" in p or "/textures/item/" in p for p in files))

    def test_unreserved_tripwire_states_keep_native_models(self):
        self.build()
        states = json.loads((self.output / crop.STATE_PATH).read_text())["variants"]
        self.assertEqual(len(states),128)
        stage_models,_ = crop.models()
        for key,value in states.items():
            parsed = dict(part.split("=") for part in key.split(","))
            directions = [parsed[face]=="true" for face in crop.SIDES]
            index = 16*(parsed["powered"]=="true") + sum(1<<n for n,enabled in enumerate(directions) if enabled)
            reserved = parsed["disarmed"]=="true" and parsed["attached"]=="false" and index<len(stage_models)
            if reserved:
                self.assertEqual(value,{"model":stage_models[index]})
                self.assertTrue(value["model"].startswith("dunerealms:block/crops/"))
            else:
                native_key = ",".join(f"{name}={parsed[name]}" for name in ("attached","east","north","south","west"))
                self.assertEqual(value,self.native[native_key])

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
