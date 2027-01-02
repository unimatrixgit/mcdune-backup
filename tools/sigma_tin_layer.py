import sys,hashlib,zipfile,struct
from pathlib import Path
src,dest=map(Path,sys.argv[1:])
assert hashlib.sha256(src.read_bytes()).hexdigest()=='439d0c498ea37a20040092d03d3ff2a6ee9551fffe69f6cbfab0cb4e24070dc2'
assert not dest.exists()
key='assets/minecraft/textures/block/gilded_blackstone.png'
tiles={k:(Path('network/resource-pack/tin/overlay')/k).read_bytes() for k in (
    key, 'assets/minecraft/blockstates/infested_deepslate.json',
    'assets/dunerealms/items/tin/tin_ore.json',
    'assets/dunerealms/models/block/tin/tin_ore.json',
    'assets/dunerealms/textures/block/tin/tin_ore.png')}
assert tiles[key]!=tiles['assets/dunerealms/textures/block/tin/tin_ore.png']
for k,v in tiles.items():
    if k.endswith('.json'): __import__('json').loads(v)
    else: assert v.startswith(bytes.fromhex('89504e470d0a1a0a'))
with zipfile.ZipFile(src) as old,zipfile.ZipFile(dest,'x',zipfile.ZIP_DEFLATED) as out:
    for name in sorted(set(old.namelist())|tiles.keys()):
        data=tiles[name] if name in tiles else old.read(name)
        out.writestr(zipfile.ZipInfo(name),data,compress_type=zipfile.ZIP_DEFLATED)
with zipfile.ZipFile(dest) as pack:assert pack.testzip() is None
