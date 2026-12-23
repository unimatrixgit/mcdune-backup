"""Stage the scoped Dough Maker, baking catalogue and client-pack release."""
import argparse
import hashlib
import json
from pathlib import Path, PurePosixPath
import re
import shutil
import subprocess
import uuid
import zipfile

from build_regional_bedrock import archive, components, enc


ART_BASE = "3109f6dc662f4846a0c532649d7698bc76627f74"
JAVA_BASE_SHA256 = "ec363be298f3c3c05eb0914439b0f648c872b389deacf346125638289462fb21"
EI_ROOT = "DuneRealmsGUI/executableitems/regional-cooking/"
ASSET_ROOTS = (
    "network/resource-pack/central/legacy/",
    "network/resource-pack/central/overlay/",
    "network/resource-pack/coffee/overlay/",
    "network/resource-pack/dune-items/custom/",
    "network/resource-pack/worm-lifecycle/overlay/",
    "network/resource-pack/regional-foods/overlay/",
)
SCOPED_ASSET = re.compile(
    r"assets/(?:dunerealms/(?:items/|models/item/|textures/item/)[a-z0-9_/-]+\.(?:json|png)"
    r"|minecraft/items/(?:orange|yellow)_dye\.json)"
)
NEW_ID = re.compile(r"[a-z][a-z0-9_]*")


def digest(path, algorithm="sha256"):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, algorithm).hexdigest()


def git(*args):
    return subprocess.check_output(["git", *args], text=True, encoding="utf-8").strip()


def scoped_sources():
    paths = git("diff", "--name-only", "--diff-filter=AM", ART_BASE, "HEAD").splitlines()
    items = git(
        "diff", "--name-only", "--diff-filter=A", ART_BASE, "HEAD", "--", EI_ROOT
    ).splitlines()
    overlay = {}
    for filename in paths:
        prefix = next((root for root in ASSET_ROOTS if filename.startswith(root)), None)
        if not prefix:
            continue
        key = filename.removeprefix(prefix)
        if not SCOPED_ASSET.fullmatch(key):
            raise ValueError(f"Unapproved pack overlay path: {filename}")
        data = Path(filename).read_bytes()
        if key in overlay and overlay[key] != data:
            raise ValueError(f"Two sources disagree for {key}")
        overlay[key] = data
    if not overlay or not items:
        raise ValueError("No combined release assets or new EI item definitions")
    return overlay, items


def valid_entries(pack):
    names = set()
    for entry in pack.infolist():
        path = PurePosixPath(entry.filename)
        if path.is_absolute() or ".." in path.parts or "\\" in str(path) or entry.filename in names:
            raise ValueError(f"Invalid or duplicate pack path: {entry.filename}")
        names.add(entry.filename)
        yield entry


def register_item_sprites(base_pack, overlay):
    atlas_path = "assets/minecraft/atlases/items.json"
    with zipfile.ZipFile(base_pack) as pack:
        atlas = json.loads(pack.read(atlas_path))
    sources = atlas["sources"]
    registered = {entry.get("sprite", entry.get("resource")) for entry in sources
                  if entry.get("type") == "minecraft:single"}
    texture_prefix = "assets/dunerealms/textures/"
    for name in sorted(overlay):
        if not (name.startswith(texture_prefix + "item/") and name.endswith(".png")):
            continue
        sprite = "dunerealms:" + name.removeprefix(texture_prefix).removesuffix(".png")
        if sprite not in registered:
            sources.append({"type": "minecraft:single", "resource": sprite, "sprite": sprite})
            registered.add(sprite)
    overlay[atlas_path] = enc(atlas)


def write_java(base, output, overlay):
    if digest(base) != JAVA_BASE_SHA256:
        raise ValueError("The live Java baseline failed the pinned SHA-256 check")
    register_item_sprites(base, overlay)
    pending = dict(overlay)
    with zipfile.ZipFile(base) as old, zipfile.ZipFile(output, "x", zipfile.ZIP_DEFLATED,
                                                    compresslevel=4) as new:
        for entry in valid_entries(old):
            if entry.is_dir():
                new.writestr(entry, b"")
                continue
            data = pending.pop(entry.filename, None)
            if data is None:
                with old.open(entry) as source, new.open(entry, "w") as target:
                    shutil.copyfileobj(source, target)
            else:
                new.writestr(entry, data)
        for name, data in sorted(pending.items()):
            new.writestr(name, data)
    return sorted(pending)


def item_texture(pack, model):
    namespace, key = model.split(":", 1)
    item = json.loads(pack.read(f"assets/{namespace}/items/{key}.json"))["model"]
    if item["type"] != "minecraft:model":
        raise ValueError(f"Expected a direct item model for {model}")
    namespace, key = item["model"].split(":", 1)
    texture = json.loads(pack.read(f"assets/{namespace}/models/{key}.json"))["textures"]["layer0"]
    namespace, key = texture.split(":", 1)
    return f"assets/{namespace}/textures/{key}.png"


def build_bedrock(output, java_pack, rows, overlay):
    mapping = {"format_version": 2, "items": {}}
    atlas = {}
    files = {}
    translations = []
    with zipfile.ZipFile(java_pack) as pack:
        for row in rows:
            ident = row["id"]
            icon = "dr_spice_baking_" + ident
            identifier = "dunerealms:" + icon
            texture = "textures/items/spice_baking/" + ident
            atlas[icon] = {"textures": texture}
            files[texture + ".png"] = pack.read(item_texture(pack, row["model"]))
            mapping["items"].setdefault("minecraft:" + row["material"], []).append({
                "type": "definition", "model": row["model"], "bedrock_identifier": identifier,
                "display_name": row["name"], "bedrock_options": {
                    "icon": icon, "allow_offhand": True, "creative_category": "items",
                },
                "components": components(row),
            })
            translations.append(f"item.{identifier}.name={row['name']}")

        existing = {}
        new_models = {row["model"] for row in rows}
        for path in pack.namelist():
            if not (path.startswith("assets/dunerealms/items/") and path.endswith(".json")):
                continue
            model = "dunerealms:" + path.removeprefix("assets/dunerealms/items/").removesuffix(".json")
            if model in new_models:
                continue
            try:
                texture = item_texture(pack, model)
            except (KeyError, ValueError):
                continue
            if texture in overlay:
                existing[model] = texture

    identity = "https://www.dunerealms.com/packs/spice-and-baking/bedrock/v1"
    files["manifest.json"] = enc({
        "format_version": 2,
        "header": {
            "name": "DuneRealms Spice & Baking",
            "description": "Original regional food and baking artwork",
            "uuid": str(uuid.uuid5(uuid.NAMESPACE_URL, identity)),
            "version": [1, 0, 0], "min_engine_version": [1, 21, 0],
        },
        "modules": [{"type": "resources", "version": [1, 0, 0],
                     "uuid": str(uuid.uuid5(uuid.NAMESPACE_URL, identity + "/resources"))}],
    })
    files["textures/item_texture.json"] = enc({
        "resource_pack_name": "dunerealms_spice_baking", "texture_name": "atlas.items",
        "texture_data": atlas,
    })
    files["texts/en_US.lang"] = ("\n".join(translations) + "\n").encode()
    (output / "DuneRealms-Spice-Baking-Bedrock-v1.mcpack").write_bytes(archive(files))
    (output / "dunerealms-spice-baking-v2.json").write_bytes(enc(mapping))
    (output / "bedrock-replacements.json").write_bytes(enc(existing))
    sprite_paths = set(existing.values())
    (output / "bedrock-replacement-sprites.zip").write_bytes(
        archive({path: overlay[path] for path in sprite_paths})
    )
    return sorted(existing)


def stage(base, output, source):
    if git("rev-parse", "HEAD") != source:
        raise ValueError("Source commit differs from the checked-out revision")
    overlay, definitions = scoped_sources()
    catalogue = json.loads(Path("network/content-assets/cookbook/regional-cooking.json").read_bytes())
    rows = {row["id"]: row for row in catalogue["items"]}
    if len(rows) != len(catalogue["items"]):
        raise ValueError("Duplicate catalogue item IDs")
    items = output / "items"
    items.mkdir()
    new_rows = []
    for name in sorted(definitions):
        path = Path(name)
        ident = path.stem
        if not NEW_ID.fullmatch(ident) or path.suffix != ".yml" or path.parent.as_posix() != EI_ROOT.rstrip("/"):
            raise ValueError(f"Invalid new item definition: {name}")
        row = rows[ident]
        definition = json.loads(path.read_bytes())
        if definition["itemModel"] != row["model"] or definition["material"].lower() != row["material"]:
            raise ValueError(f"EI definition disagrees with catalogue: {ident}")
        shutil.copyfile(path, items / path.name)
        new_rows.append(row)

    java_pack = output / f"DuneRealms-Network-{source}.zip"
    added = write_java(base, java_pack, overlay)
    changed_models = build_bedrock(output, java_pack, new_rows, overlay)
    proof = {
        "sourceCommit": source,
        "baseJavaSha256": JAVA_BASE_SHA256,
        "javaPack": {"file": java_pack.name, "sha1": digest(java_pack, "sha1"), "sha256": digest(java_pack)},
        "newArchiveEntries": added,
        "overlay": {name: hashlib.sha256(data).hexdigest() for name, data in sorted(overlay.items())},
        "newItems": [row["id"] for row in new_rows],
        "bedrockExistingModels": changed_models,
    }
    (output / "pack-proof.json").write_bytes(enc(proof))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--source", required=True)
    args = parser.parse_args()
    stage(args.base, args.output, args.source)
