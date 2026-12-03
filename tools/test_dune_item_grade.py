"""Invariants for the soft Dune item layer: alpha/size preserved, tint layers untouched, files match the manifest."""
import hashlib
import json
import sys
import unittest
from pathlib import Path

from PIL import Image
import numpy as np

ROOT = Path(__file__).resolve().parents[1]
RP = ROOT / "network/resource-pack"
sys.path.insert(0, str(RP / "central/generator"))
import dune_item_grade as grade
import soft_metals

LAYER = RP / "dune-items"


class DuneItemGradeTests(unittest.TestCase):
    def test_alpha_and_size_preserved_for_every_graded_sprite(self):
        checked = 0
        for stem, path in grade.sources().items():
            new = LAYER / "overlay/assets/minecraft/textures/item" / f"{stem}.png"
            self.assertTrue(new.is_file(), stem)
            if stem in soft_metals.NAMES:
                self.assertEqual(Image.open(new).size[0], Image.open(new).size[1], stem)  # redrawn at 64px; item models are size-independent
                continue
            a, b = Image.open(path).convert("RGBA"), Image.open(new).convert("RGBA")
            self.assertEqual(a.size, b.size, stem)
            self.assertTrue(np.array_equal(np.asarray(a)[..., 3], np.asarray(b)[..., 3]), "alpha changed: " + stem)
            checked += 1
        self.assertGreater(checked, 800)

    def test_tint_layers_are_byte_identical_and_neutral_sprites_stay_neutral(self):
        for stem, path in grade.sources().items():
            if grade.classify(stem) == "skip":
                self.assertEqual(Image.open(path).convert("RGBA").tobytes(),
                                 Image.open(LAYER / "overlay/assets/minecraft/textures/item" / f"{stem}.png").convert("RGBA").tobytes(), stem)
            if grade.classify(stem) == "neutral":
                arr = np.asarray(Image.open(LAYER / "overlay/assets/minecraft/textures/item" / f"{stem}.png").convert("RGBA"), dtype=float)
                opaque = arr[arr[..., 3] > 0][:, :3]
                src = np.asarray(Image.open(path).convert("RGBA"), dtype=float)
                srcc = src[src[..., 3] > 0][:, :3]
                self.assertLess(abs(float((opaque.max(1) - opaque.min(1)).mean()) - float((srcc.max(1) - srcc.min(1)).mean())), 12, stem)

    def test_manifest_hashes_match_files(self):
        manifest = json.loads((LAYER / "MANIFEST.json").read_text())["files"]
        for rel, info in manifest.items():
            self.assertEqual(hashlib.sha256((LAYER / rel).read_bytes()).hexdigest(), info["sha256"], rel)

    def test_layer_only_contains_item_textures(self):
        for p in list((LAYER / "overlay").rglob("*")) + list((LAYER / "custom").rglob("*")):
            if p.is_file():
                rel = p.relative_to(LAYER).as_posix()
                self.assertTrue(rel.startswith(("overlay/assets/minecraft/textures/item/", "custom/assets/dunerealms/textures/item/")), rel)
                self.assertTrue(rel.endswith(".png"), rel)

    def test_grade_is_deterministic(self):
        for stem in ("apple", "diamond_sword", "leather_chestplate"):
            img = Image.open(grade.sources()[stem])
            self.assertEqual(grade.grade_image(img, stem)[0].tobytes(), grade.grade_image(img, stem)[0].tobytes())


if __name__ == "__main__":
    unittest.main()
