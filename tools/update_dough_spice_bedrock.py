"""Produce scoped Bedrock pack replacements without altering live mappings or packs."""
import argparse
import hashlib
import json
from pathlib import Path, PurePosixPath
import zipfile


def read_json(path):
    return json.loads(path.read_bytes())


def dir_mappings(root):
    for path in sorted(root.glob("*.json")):
        data = read_json(path)
        if data.get("format_version") != 2 or not isinstance(data.get("items"), dict):
            continue
        for carrier, records in data["items"].items():
            for record in records:
                if isinstance(record.get("model"), str):
                    yield carrier, record


def replacements(artifact, mappings, baselines, output):
    models = read_json(artifact / "bedrock-replacements.json")
    icons = {}
    seen = set()
    for carrier, record in dir_mappings(mappings):
        model = record["model"]
        seen.add((carrier, model))
        path = models.get(model)
        if path is None:
            continue
        icon = record.get("bedrock_options", {}).get("icon")
        if not isinstance(icon, str):
            raise ValueError(f"No Bedrock icon is recorded for {model}")
        if icon in icons and icons[icon] != path:
            raise ValueError(f"Existing Bedrock models share conflicting icon {icon}")
        icons[icon] = path

    new_mapping = read_json(artifact / "dunerealms-spice-baking-v2.json")
    for carrier, records in new_mapping["items"].items():
        for record in records:
            if (carrier, record["model"]) in seen:
                raise ValueError(f"New Bedrock mapping repeats {record['model']}")

    if len({path.name for path in baselines}) != len(baselines):
        raise ValueError("Duplicate input Bedrock pack names")
    output.mkdir(parents=True, exist_ok=True)
    receipt = {}
    matched = set()
    with zipfile.ZipFile(artifact / "bedrock-replacement-sprites.zip") as sprites:
        for baseline in baselines:
            with zipfile.ZipFile(baseline) as pack:
                atlas_name = "textures/item_texture.json"
                if atlas_name not in pack.namelist():
                    continue
                atlas = json.loads(pack.read(atlas_name))["texture_data"]
                targets = {}
                pack_entries = set(pack.namelist())
                if len(pack_entries) != len(pack.infolist()):
                    raise ValueError(f"Duplicate entries in {baseline.name}")
                for icon in icons.keys() & atlas.keys():
                    sprite = atlas[icon]["textures"]
                    if not isinstance(sprite, str):
                        raise ValueError(f"Unsupported atlas target for {icon} in {baseline.name}")
                    path = PurePosixPath(sprite)
                    if path.is_absolute() or ".." in path.parts:
                        raise ValueError(f"Invalid atlas path for {icon}")
                    filename = sprite + ".png"
                    if filename not in pack_entries:
                        raise ValueError(f"Missing atlas sprite {filename} in {baseline.name}")
                    data = sprites.read(icons[icon])
                    if filename in targets and targets[filename] != data:
                        raise ValueError(f"Conflicting replacement sprite: {filename}")
                    if pack.read(filename) != data:
                        targets[filename] = data
                    matched.add(icon)
                if not targets:
                    continue

                manifest = json.loads(pack.read("manifest.json"))
                for section in [manifest["header"], *manifest["modules"]]:
                    version = section["version"]
                    if len(version) != 3 or any(not isinstance(n, int) or n < 0 for n in version):
                        raise ValueError(f"Unsupported manifest version in {baseline.name}")
                    version[2] += 1
                targets["manifest.json"] = (json.dumps(manifest, indent=2, ensure_ascii=False) + chr(10)).encode()
                candidate = output / baseline.name
                with zipfile.ZipFile(candidate, "x", zipfile.ZIP_DEFLATED) as staged:
                    for entry in pack.infolist():
                        staged.writestr(entry, targets[entry.filename] if entry.filename in targets
                                        else pack.read(entry))
                receipt[baseline.name] = {
                    "sourceSha256": hashlib.sha256(baseline.read_bytes()).hexdigest(),
                    "stagedSha256": hashlib.sha256(candidate.read_bytes()).hexdigest(),
                    "changedEntries": sorted(targets),
                }

    if set(icons) != matched:
        raise ValueError("Missing Bedrock texture atlas icons: " + ", ".join(sorted(set(icons) - matched)))
    (output / "bedrock-existing-proof.json").write_text(json.dumps(receipt, indent=2) + chr(10),
                                                       encoding="utf-8")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--artifact", type=Path, required=True)
    parser.add_argument("--mappings", type=Path, required=True)
    parser.add_argument("--pack", type=Path, action="append", required=True)
    parser.add_argument("--output", type=Path, required=True)
    options = parser.parse_args()
    replacements(options.artifact, options.mappings, options.pack, options.output)
