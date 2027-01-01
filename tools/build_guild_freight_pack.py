"""Layer Guild freight models over the immutable current Java pack."""
import hashlib
import json
from pathlib import Path
import struct
import sys
import zipfile

base, stage, commit = sys.argv[1:]
assert hashlib.sha256(Path(base).read_bytes()).hexdigest() == "182176c4ba37d7f38184061a9c32e62a0658f8b638faff904125bb45034a10e0"
catalog = Path("DuneChest/src/main/resources/guild-freight.tsv").read_text(encoding="utf8")
keys = [line.split("\t")[0] for line in catalog.splitlines()]
assert len(set(keys)) == len(keys) == 342
target = Path(stage) / f"DuneRealms-Network-{commit}.zip"
assets = "assets/dunerealms/"
with zipfile.ZipFile(base) as src, zipfile.ZipFile(target, "w", zipfile.ZIP_DEFLATED) as dst:
    for name in src.namelist():
        dst.writestr(name, src.read(name))
    machines = ["boxing_machine", "minor_guild_freighter", "transmutator"]
    for key in keys + machines:
        model = "tekkit/" + key if key in machines else "freight/" + key.replace(":", "/")
        overlay = Path("network/resource-pack/regional-foods/overlay") / assets
        if key in keys[324:]:
            for folder in ("items", "models/block"):
                asset = folder + "/" + model + ".json"
                data = (overlay / asset).read_bytes()
                assert json.loads(data)
                dst.writestr(assets + asset, data)
            continue
        raw = Path("network/resource-pack/guild-freight", key.replace(":", "_") + ".png").read_bytes()
        assert raw[:4] == b"\x89PNG" and struct.unpack(">II", raw[16:24]) == (64, 32)
        texture = "dunerealms:block/" + model
        dst.writestr(assets + "textures/block/" + model + ".png", raw)
        dst.writestr(assets + "items/" + model + ".json", json.dumps({"model":{"type":"minecraft:model","model":texture}}))
        faces = {d: {"texture":"#box","uv":[8,0,16,16] if d in ("up","down") else [0,0,8,16]}
                 for d in ("up","down","north","south","west","east")}
        block = {"parent":"minecraft:block/block","textures":{"box":texture,"particle":texture},
                 "elements":[{"from":[0,0,0],"to":[16,16,16],"faces":faces}]}
        dst.writestr(assets + "models/block/" + model + ".json", json.dumps(block))
    assert len(set(dst.namelist())) == len(dst.namelist())
with zipfile.ZipFile(target) as jar:
    assert jar.testzip() is None
raw = target.read_bytes()
proof = dict(file=target.name, source=commit, sha1=hashlib.sha1(raw).hexdigest(), sha256=hashlib.sha256(raw).hexdigest())
(Path(stage) / "proof.json").write_text(json.dumps(proof))
print(proof)
