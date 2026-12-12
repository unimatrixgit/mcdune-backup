"""Patch only crop models in the verified network pack."""
import hashlib
import json
from pathlib import Path
import sys
import zipfile

base, output, commit = sys.argv[1:]
assert hashlib.sha256(Path(base).read_bytes()).hexdigest() == "c4efa4ad811147683e9c6a5abbdcb2cc462ead3bc52fefc2b5138d508a1838e9"
root = Path("network/resource-pack/regional-crop-blocks")
states = "assets/minecraft/blockstates/"
models = "assets/dunerealms/models/block/crops/"
removed = {states + name + ".json" for name in ("acacia_sapling", "mangrove_propagule", "pitcher_crop", "torchflower_crop")}
removed.update(models + name + ".json" for name in ("empty", "red_grapes_tall_2", "red_grapes_tall_3", "white_grapes_tall_2", "white_grapes_tall_3"))
wire = states + "tripwire.json"
data = (root / "overlay" / wire).read_bytes()
variants = json.loads(data)["variants"]
assert len(variants) == 128
expected = [m for crop in json.loads((root / "crop-states.json").read_bytes())["crops"] for m in crop["models"]]
for code, model in enumerate(expected, 1):
    values = {name: bool(code & (1 << bit)) for bit, name in enumerate(("north", "east", "south", "west", "powered", "disarmed"))}
    values["attached"] = False
    key = ",".join(f"{k}={str(v).lower()}" for k, v in sorted(values.items()))
    assert variants[key]["model"] == model
out = Path(output)
out.mkdir(exist_ok=True)
target = out / f"DuneRealms-Network-{commit}.zip"
with zipfile.ZipFile(base) as old, zipfile.ZipFile(target, "w", zipfile.ZIP_DEFLATED) as new:
    for name in sorted(old.namelist()):
        if name in removed or name.endswith("/"):
            continue
        entry = zipfile.ZipInfo(name)
        new.writestr(entry, data if name == wire else old.read(name), compress_type=zipfile.ZIP_DEFLATED)
with zipfile.ZipFile(target) as z:
    assert z.testzip() is None and z.read(wire) == data
    for model in expected:
        if model.startswith("dunerealms:"):
            assert "assets/" + model.replace(":", "/models/") + ".json" in z.namelist()
    for name in z.namelist():
        if name.startswith(states) and name != wire:
            assert b"dunerealms:block/crops/" not in z.read(name), name
raw = target.read_bytes()
proof = dict(file=target.name, source=commit, sha1=hashlib.sha1(raw).hexdigest(), sha256=hashlib.sha256(raw).hexdigest())
(out / "proof.json").write_text(json.dumps(proof))
print(proof)
