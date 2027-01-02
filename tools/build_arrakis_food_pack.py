"""Build the Arrakis food overlay onto the verified shared pack."""
import hashlib, json, sys, zipfile
from pathlib import Path
base, stage, commit = sys.argv[1:]
assert hashlib.sha256(Path(base).read_bytes()).hexdigest() == "beb07137a658fa5eddc08d9ce08eb0fa073226fa72899453ffb1101d1ed53348"
catalog = json.loads(Path("network/content-assets/cookbook/regional-cooking.json").read_text(encoding="utf8"))
names = {"dates","desert_salad","desert_salad_seeds","desert_lavas","desert_ramazan_pidesi","desert_spice_simit","desert_gozleme","desert_etli_pide","desert_hurmali_corek","desert_hurmali_baklava","desert_un_helvasi","desert_sekerpare"}
assert names - {r["id"] for r in catalog["items"] if r["world"]=="arrakis"} == {"desert_salad","desert_salad_seeds"}
for suffix in ("","_smuggled"):
    recipe = json.loads(Path("network/arrakis/plugins/ExecutableCrafting/recipes/spice_paste"+suffix+".yml").read_text())
    assert 'minecraft:dried_kelp' in recipe["input1"] and '"executableitems:ei-id":"cabbage"' in recipe["input1"]
target = Path(stage) / f"DuneRealms-Network-{commit}.zip"
with zipfile.ZipFile(base) as src, zipfile.ZipFile(target,"w",zipfile.ZIP_DEFLATED) as dst:
    for name in src.namelist():
        dst.writestr(name,src.read(name))
    for key in sorted(names):
        for folder, ext in (("items","json"),("models/item","json"),("textures/item","png")):
            name = f"assets/dunerealms/{folder}/cooking/{key}.{ext}"
            raw = (Path("network/resource-pack/coffee/overlay")/name).read_bytes()
            if ext=="json": json.loads(raw)
            else: assert raw.startswith(b"\x89PNG")
            dst.writestr(name,raw)
    assert len(set(dst.namelist())) == len(dst.namelist())
with zipfile.ZipFile(target) as jar:
    assert jar.testzip() is None
raw = target.read_bytes()
proof = dict(file=target.name,source=commit,sha1=hashlib.sha1(raw).hexdigest(),sha256=hashlib.sha256(raw).hexdigest())
(Path(stage)/"proof.json").write_text(json.dumps(proof))
