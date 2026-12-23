import json
import unittest

import fuel_item_art as art


class FuelItemArtTests(unittest.TestCase):
    def test_both_items_have_texture_model_and_definition(self):
        files = art.files()
        for kind in ("infused_charcoal", "alchemical_coal"):
            self.assertTrue(files[f"assets/dunerealms/textures/item/cooking/{kind}.png"].startswith(b"\x89PNG"))
            model = json.loads(files[f"assets/dunerealms/models/item/cooking/{kind}.json"])
            self.assertEqual(model["textures"]["layer0"], f"dunerealms:item/cooking/{kind}")
            definition = json.loads(files[f"assets/dunerealms/items/cooking/{kind}.json"])
            self.assertEqual(definition["model"]["model"], f"dunerealms:item/cooking/{kind}")

    def test_art_is_deterministic_and_distinct(self):
        self.assertEqual(art.files(), art.files())
        self.assertNotEqual(art.image("infused_charcoal"), art.image("alchemical_coal"))

    def test_sprites_are_sixteen_square_with_transparent_corners(self):
        for kind in art.LUMPS:
            img = art.image(kind)
            self.assertEqual((len(img), len(img[0])), (16, 16))
            self.assertEqual(img[0][0][3], 0)
            self.assertGreater(sum(1 for row in img for p in row if p[3]), 60)


if __name__ == "__main__":
    unittest.main()
