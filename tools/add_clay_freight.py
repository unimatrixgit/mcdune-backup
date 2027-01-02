"""Extend the pinned lobby pack without replacing any unrelated assets."""
from pathlib import Path
from zipfile import ZipFile, ZipInfo, ZIP_DEFLATED
import hashlib, sys, json
base, out = map(Path, sys.argv[1:])
assert hashlib.sha256(base.read_bytes()).hexdigest() == "29a94e88bf21c38d34189e7f439bea4b7effe36a69914015bdffba8db61279db"
prefix = "assets/dunerealms/"
with ZipFile(base) as old:
    extra = {}
    for key in ("bricks", "clay_ball"):
        for folder, ext in (("textures/block", "png"), ("items", "json"), ("models/block", "json")):
            name = prefix + folder + "/freight/minecraft/" + key + "." + ext
            if ext == "png":
                raw = Path("network/resource-pack/guild-freight/minecraft_" + key + ".png").read_bytes()
                assert raw[16:24].hex() == "0000004000000020"
            else:
                raw = old.read(name.replace(key+".json", "stone_bricks.json")).replace(b"/stone_bricks", b"/"+key.encode())
                assert json.loads(raw) and ("/"+key).encode() in raw
            extra[name] = raw
    assert not extra.keys() & set(old.namelist())
    with ZipFile(out, "w") as new:
        for name in old.namelist():
            new.writestr(ZipInfo(name), old.read(name), compress_type=ZIP_DEFLATED)
        for name, data in extra.items():
            new.writestr(ZipInfo(name), data, compress_type=ZIP_DEFLATED)
    with ZipFile(out) as new:
        assert new.testzip() is None and set(new.namelist()) == set(old.namelist()) | extra.keys()
        assert all(new.read(n) == old.read(n) for n in old.namelist())
