import io
import json
import unittest
from pathlib import Path

from PIL import Image

import build_kitchen_additions as kitchen

OVERLAY = kitchen.REPO / "network/resource-pack/kitchen-additions/overlay"


class KitchenAdditionsTests(unittest.TestCase):
    def test_committed_overlay_matches_a_fresh_build(self):
        built = kitchen.build()
        committed = {p.relative_to(OVERLAY).as_posix(): p for p in OVERLAY.rglob("*") if p.is_file()}
        self.assertEqual(set(built), set(committed))
        for name, data in built.items():
            if name.endswith(".png"):
                fresh = Image.open(io.BytesIO(data)).convert("RGBA")
                old = Image.open(committed[name]).convert("RGBA")
                self.assertEqual(fresh.size, old.size, name)
                self.assertEqual(fresh.tobytes(), old.tobytes(), name)
            else:
                self.assertEqual(data, committed[name].read_bytes(), name)

    def test_every_item_definition_points_at_an_existing_model_and_texture(self):
        for definition in (OVERLAY / "assets/dunerealms/items/cooking").glob("*.json"):
            model = json.loads(definition.read_text())["model"]["model"]
            name = model.split(":", 1)[1]
            model_file = OVERLAY / f"assets/dunerealms/models/{name}.json"
            self.assertTrue(model_file.is_file(), model)
            textures = json.loads(model_file.read_text())["textures"]
            for ref in textures.values():
                if ref.startswith("dunerealms:"):
                    self.assertTrue((OVERLAY / f"assets/dunerealms/textures/{ref.split(':', 1)[1]}.png").is_file(), ref)

    def test_dough_maker_faces_are_sixty_four_square_like_the_mill(self):
        for face in ("top", "front", "side"):
            image = Image.open(OVERLAY / f"assets/dunerealms/textures/block/workshops/dough_maker_{face}.png")
            self.assertEqual(image.size, (64, 64))


if __name__ == "__main__":
    unittest.main()
