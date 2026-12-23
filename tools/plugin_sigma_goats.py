"""Build Sigma goat overlays from explicitly pinned live archives."""
import argparse
import json
from pathlib import Path
import subprocess
from tempfile import TemporaryDirectory

from plugin_wild_update import digest, read_archive, write_archive

CLASS = "com/example/duneterrain/PlanetMobs.class"
BIOMES = ("snowy_slopes", "frozen_peaks", "jagged_peaks")


def read_pinned(path, sha):
    payload = path.read_bytes()
    if digest(payload) != sha:
        raise ValueError(f"Unexpected baseline: {path.name}")
    return read_archive(payload)


def assemble(terrain, terrain_sha, biomes, biomes_sha, output, classpath):
    existing = read_pinned(terrain, terrain_sha)
    pack = read_pinned(biomes, biomes_sha)
    for biome in BIOMES:
        path = f"data/minecraft/worldgen/biome/{biome}.json"
        data = json.loads(pack[path])
        creatures = data["spawners"]["creature"]
        if any(spawner["type"] == "minecraft:goat" for spawner in creatures):
            raise ValueError(f"Goats already registered: {biome}")
        creatures.append({"type": "minecraft:goat", "weight": 5, "minCount": 1, "maxCount": 3})
        pack[path] = (json.dumps(data, ensure_ascii=False, indent=2) + "\n").encode()
    with TemporaryDirectory() as temporary:
        retained = Path(temporary) / "retained.class"
        changed = Path(temporary) / "changed.class"
        retained.write_bytes(existing[CLASS])
        helper = Path(__file__).with_name("SigmaGoatMerge.java")
        subprocess.run(["java", "--class-path", classpath, str(helper), str(retained), str(changed)], check=True)
        existing[CLASS] = changed.read_bytes()
    output.mkdir()
    (output / terrain.name).write_bytes(write_archive(existing))
    (output / biomes.name).write_bytes(write_archive(pack))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("terrain", type=Path)
    parser.add_argument("terrain_sha")
    parser.add_argument("biomes", type=Path)
    parser.add_argument("biomes_sha")
    parser.add_argument("output", type=Path)
    parser.add_argument("classpath", help="ASM core and tree JARs")
    assemble(**vars(parser.parse_args()))
