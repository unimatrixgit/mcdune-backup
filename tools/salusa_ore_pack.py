"""Package the Salusa biome filter, with optional exact native biome comparison."""
import argparse
import json
from pathlib import Path
import re
from zipfile import ZipFile, ZipInfo

BIOMES = {
    "jagged_peaks", "snowy_slopes", "stony_peaks", "windswept_gravelly_hills",
    "eroded_badlands", "badlands", "desert", "deep_dark", "dripstone_caves",
}
KAITAIN_BIOMES = {
    "flower_forest", "meadow", "sunflower_plains", "birch_forest", "savanna",
    "savanna_plateau", "windswept_savanna", "river", "ocean", "beach", "plains",
    "dark_forest", "cherry_grove", "taiga",
}
PATH = "data/minecraft/worldgen/biome/"
DRY = {"minecraft:spring_water", "minecraft:fossil_upper", "minecraft:fossil_lower"}
ORE = re.compile(r"minecraft:ore_(?:coal|copper|diamond|emerald|gold|iron|lapis|redstone)(?:_|$)")


def content(source):
    if BIOMES & KAITAIN_BIOMES:
        raise ValueError("The Salusa overrides intersect the existing Kaitain palette")
    expected = {"pack.mcmeta"} | {PATH + biome + ".json" for biome in BIOMES}
    actual = {file.relative_to(source).as_posix() for file in source.rglob("*") if file.is_file()}
    if expected != actual:
        raise ValueError("Unexpected Salusa biome datapack entries")
    raw = {name: (source / name).read_bytes() for name in sorted(expected)}
    version = json.loads(raw["pack.mcmeta"])["pack"]
    if version["min_format"] != [107, 1] or version["max_format"] != [107, 1]:
        raise ValueError("Wrong pinned 26.2 datapack format")
    for name in sorted(expected - {"pack.mcmeta"}):
        row = json.loads(raw[name])
        if len(row["features"]) != 11 or any(ORE.match(feature) or feature in DRY for group in row["features"] for feature in group):
            raise ValueError("Unfiltered vanilla ore feature or decoration stage drift: " + name)
    deep = json.loads(raw[PATH + "deep_dark.json"])
    if "minecraft:sculk_patch_deep_dark" not in {f for group in deep["features"] for f in group}:
        raise ValueError("Deep Dark sculk generation must remain enabled")
    return raw


def verify_against_native(raw, paper):
    with ZipFile(paper) as archive:
        version = json.loads(archive.read("version.json"))
        if version["id"] != "26.2" or version["pack_version"]["data_major"] != 107:
            raise ValueError("Unexpected native biome source")
        removed = {}
        for biome in sorted(BIOMES):
            name = PATH + biome + ".json"
            original = json.loads(archive.read(name))
            old_features = original["features"]
            original["features"] = [[f for f in group if not ORE.match(f) and f not in DRY] for group in old_features]
            if original != json.loads(raw[name]):
                raise ValueError("Unrelated native biome behavior changed: " + name)
            removed[biome] = sum(len(a) - len(b) for a, b in zip(old_features, original["features"]))
        return removed


def package(source, destination, paper=None):
    raw = content(source)
    if paper is not None:
        print(json.dumps(verify_against_native(raw, paper), sort_keys=True))
    with ZipFile(destination, "x") as archive:
        for name, value in raw.items():
            entry = ZipInfo(name)
            entry.create_system = 0
            archive.writestr(entry, value)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path)
    parser.add_argument("destination", type=Path)
    parser.add_argument("--paper", type=Path)
    args = parser.parse_args()
    package(args.source, args.destination, args.paper)
