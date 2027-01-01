import sys,hashlib,zipfile,struct
from pathlib import Path
src,dest=map(Path,sys.argv[1:])
assert hashlib.sha256(src.read_bytes()).hexdigest()=='ff1645415ac9ea1935e0e34c2886eae7b718ab4a3428aa124aec031cc953f3bc'
tiles={'assets/minecraft/textures/block/'+p.name:p.read_bytes() for p in Path('network/resource-pack/guild-stone').glob('*.png')}
assert len(set(tiles.values()))==len(tiles)==12
with zipfile.ZipFile(src) as old,zipfile.ZipFile(dest,'w',zipfile.ZIP_DEFLATED) as out:
    for name in sorted(set(old.namelist())|tiles.keys()):
        data=tiles[name] if name in tiles else old.read(name)
        if name in tiles:assert struct.unpack('>II',data[16:24])==(32,32)
        out.writestr(zipfile.ZipInfo(name),data,compress_type=zipfile.ZIP_DEFLATED)
with zipfile.ZipFile(dest) as pack:assert pack.testzip() is None
