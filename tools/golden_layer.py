import sys,hashlib,zipfile,struct
from pathlib import Path
src,dest=map(Path,sys.argv[1:])
assert hashlib.sha256(src.read_bytes()).hexdigest()=='b2e976bb9c199ed52cc56ca2b8225e0a56212424ee7e8b3ed3abf2550a3b8d42'
base=Path('network/resource-pack/regional-foods/overlay')
tiles={p.relative_to(base).as_posix():p.read_bytes() for p in base.glob('assets/dunerealms/**/building/golden_*')}
assert len(tiles)==56
for k,v in tiles.items():
    if k.endswith('.json'): __import__('json').loads(v)
    else: assert v.startswith(bytes.fromhex('89504e470d0a1a0a'))
with zipfile.ZipFile(src) as old,zipfile.ZipFile(dest,'w',zipfile.ZIP_DEFLATED) as out:
    for name in sorted(set(old.namelist())|tiles.keys()):
        data=tiles[name] if name in tiles else old.read(name)
        out.writestr(zipfile.ZipInfo(name),data,compress_type=zipfile.ZIP_DEFLATED)
with zipfile.ZipFile(dest) as pack:assert pack.testzip() is None
