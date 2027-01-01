"""Extend the pinned lobby pack without replacing any unrelated assets."""
from pathlib import Path
from zipfile import ZipFile, ZipInfo, ZIP_DEFLATED
import hashlib, sys, json
base, out = map(Path, sys.argv[1:])
assert hashlib.sha256(base.read_bytes()).hexdigest() == "cb478272117dda7a2da7b2207847d126802b6f6eef3834b9b119b572e115e273"
prefix = "assets/dunerealms/"
with ZipFile(base) as old:
    extra = {}
    for key in ("minecraft/gravel", "item/raw_tin_block"):
        for folder, ext in (("textures/block", "png"), ("items", "json"), ("models/block", "json")):
            name = prefix + folder + "/freight/" + key + "." + ext
            if ext == "png":
                raw = Path("network/resource-pack/guild-freight/" + key.replace("/", "_") + ".png").read_bytes()
                assert raw[16:24].hex() == "0000004000000020"
            else:
                raw = old.read(name.replace(key+".json", "minecraft/stone_bricks.json")).replace(b"/minecraft/stone_bricks", b"/"+key.encode())
                assert json.loads(raw) and ("/"+key).encode() in raw
            extra[name] = raw
    assert not extra.keys() & set(old.namelist())
    replacements = {}
    folder = Path("network/resource-pack/guild-freight")
    for metal in ("iron","gold","copper","tin"):
        for stem in ("","raw_"):
            block = stem+metal+"_block"
            ns = "item" if metal=="tin" else "minecraft"
            pallet = prefix+"textures/block/freight/"+ns+"/"+block+".png"
            face = ("assets/dunerealms/" if metal=="tin" else "assets/minecraft/")+"textures/block/"+block+".png"
            for path, data in [(pallet,(folder/(ns+"_"+block+".png")).read_bytes()),(face,(folder/(block+".png")).read_bytes())]:
                (replacements if path in old.namelist() else extra)[path] = data
    for part in ("items/tin","models/block"):
        k = prefix+part+"/tin_block.json"
        extra[k.replace("tin_block","raw_tin_block")] = old.read(k).replace(b"/tin_block", b"/raw_tin_block")
    with ZipFile(out, "w") as new:
        for name in old.namelist():
            new.writestr(ZipInfo(name), replacements.get(name,old.read(name)), compress_type=ZIP_DEFLATED)
        for name, data in extra.items():
            new.writestr(ZipInfo(name), data, compress_type=ZIP_DEFLATED)
    with ZipFile(out) as new:
        assert new.testzip() is None and set(new.namelist()) == set(old.namelist()) | extra.keys()
        assert all(new.read(n) == replacements.get(n,old.read(n)) for n in old.namelist())
