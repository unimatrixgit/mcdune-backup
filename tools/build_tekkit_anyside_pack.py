"""Version the 11 any-side Tekkit sprites over the pinned network pack."""
import argparse
import hashlib
from pathlib import Path

import build_tekkit_directional_pack as pack

pack.BASE_SHA256 = "40a4eba2eaa39adb5386ec15c0860a1bc40e0f17d5f134370e1f5964f591b2ba"
TEXTURES = pack.OVERLAY / "assets/dunerealms/textures/block"
EXPECTED = {
    *(f"workshop/batbox_{face}.png" for face in ("front", "side", "top")),
    *(f"tekkit/{device}_{face}.png" for device in ("battery_box", "power_transformer")
      for face in ("front", "side", "top", "back")),
}


def build(base, output, commit):
    from zipfile import ZipFile

    if hashlib.sha256(base.read_bytes()).hexdigest() != pack.BASE_SHA256:
        raise ValueError("Published Java pack SHA-256 mismatch")
    with ZipFile(base) as archive:
        actual = {
            name.removeprefix(pack.ASSETS + "textures/block/")
            for name in archive.namelist()
            if name.startswith(pack.ASSETS + "textures/block/")
            and name.endswith(".png")
            and (candidate := TEXTURES / name.removeprefix(pack.ASSETS + "textures/block/")).is_file()
            and candidate.read_bytes() != archive.read(name)
        }
    if actual != EXPECTED:
        raise ValueError(f"Unexpected changed texture names: {actual ^ EXPECTED}")
    pack.build(base, output, commit)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path)
    parser.add_argument("--commit", required=True)
    build(**vars(parser.parse_args()))

