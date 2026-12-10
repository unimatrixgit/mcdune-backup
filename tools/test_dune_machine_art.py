import struct
import tempfile
import unittest
from pathlib import Path

import dune_machine_art as art

OVERLAY = Path(__file__).resolve().parents[1] / "network/resource-pack/machine-redesign/overlay/assets/dunerealms"


def size(path):
    data = path.read_bytes()
    assert data.startswith(b"\x89PNG\r\n\x1a\n"), path
    return struct.unpack(">II", data[16:24])


def pixels(path):
    from PIL import Image
    return list(Image.open(path).convert("RGBA").getdata())


class MachineArtTest(unittest.TestCase):
    def test_every_texture_is_a_32px_png_and_matches_the_generator(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            for rel, tile in art.build().items():
                (root / rel).parent.mkdir(parents=True, exist_ok=True)
                (root / rel).write_bytes(tile.png())
            for rel in art.build():
                target = OVERLAY / rel
                if target.exists():
                    self.assertEqual(pixels(target), pixels(root / rel), rel)  # zlib bytes differ by version, pixels do not
        for path in OVERLAY.glob("textures/block/**/*.png"):
            self.assertEqual(size(path), (32, 32), path)

    def test_every_model_texture_resolves(self):
        import json
        files = {p.relative_to(OVERLAY).as_posix() for p in OVERLAY.rglob("*") if p.is_file()}
        for model in OVERLAY.glob("models/**/*.json"):
            for value in json.loads(model.read_text())["textures"].values():
                if value.startswith("dunerealms:"):
                    self.assertIn("textures/" + value.split(":", 1)[1] + ".png", files, f"{model.name}: {value}")


if __name__ == "__main__":
    unittest.main()
