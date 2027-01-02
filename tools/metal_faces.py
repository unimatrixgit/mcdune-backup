from pathlib import Path
from PIL import Image,ImageDraw,ImageEnhance
from build_guild_pallets import render
import random,hashlib,sys
folder=Path('network/resource-pack/guild-freight')
metals={'iron':('d7dce1','c39172'),'gold':('ffc32c','ffb318'),'copper':('df8254','dc6838'),'tin':('88cad4','7ba7b6')}
def face(metal,raw):
    rng=random.Random(metal)
    rgb=bytes.fromhex(metals[metal][raw])
    def tone(k):return tuple(min(255,int(c*k)) for c in rgb)
    im=Image.new('RGB',(32,32),'#342f34')
    d=ImageDraw.Draw(im)
    if raw:
        for y in range(32):
            for x in range(32):
                u=rng.randrange(43,83)
                im.putpixel((x,y),(u,u-3,u+1))
        for y in range(-1,34,8):
            for x in range(-3+(y//8%2)*5,35,10):
                w=rng.randint(6,9)
                k=rng.uniform(.8,1.08)
                d.polygon([(x,y+3),(x+3,y),(x+w-2,y),(x+w,y+3),(x+w-2,y+7),(x+2,y+7)],tone(k*.54),'#27212b')
                d.polygon([(x+1,y+3),(x+3,y+1),(x+w-2,y+1),(x+w-1,y+3),(x+w-3,y+5),(x+2,y+5)],tone(k))
                d.line((x+1,y+3,x+3,y+1,x+w-2,y+1),tone(k*1.5))
                d.point((x+3,y+4),tone(.67))
                if metal=='copper':d.rectangle((x,y+5,x+1,y+6),'#53ac96')
    else:
        for y in range(32):
            for x in range(32):
                edge=min(x,y,31-x,31-y)
                f=(.49 if edge==0 else (1.38 if x+y<31 else .64) if edge==1 else
                   .84+.14*(31-y)/31+(.21 if 19<=x+y<=24 or x+y==27 else .07 if x+y<31 else 0))
                im.putpixel((x,y),tone(f+rng.uniform(-.022,.022)))
        for x in (4,26):
            for y in (4,26):
                d.rectangle((x,y,x+1,y+1),tone(.61));d.point((x,y),tone(1.38))
    return im
if __name__=='__main__':
    data=Path(sys.argv[1])
    atlas=data/'guild-freight.png'
    original=hashlib.sha256(atlas.read_bytes()).hexdigest()
    sprite=Image.open(atlas)
    keys=[row.split()[0] for row in (data/'guild-freight.tsv').read_text().splitlines()]
    for m in metals:
        for raw in (False,True):
            name=('raw_' if raw else '')+m+'_block'
            key=('item:' if m=='tin' else 'minecraft:')+name
            face(m,raw).save(folder/(name+'.png'))
            panel=render(key,'mineral')
            panel.save(folder/(key.replace(':','_')+'.png'))
            tile=Image.new('RGBA',(128,144))
            for i,c,b in [(32,(2/7,.5,-156/7,-2/7,.5,100/7),1),(0,(4/7,0,-32/7,-2/7,.5,-124/7),.9),(0,(4/7,0,-256/7,2/7,.5,-380/7),.75)]:
                side=ImageEnhance.Brightness(panel.crop((i,0,i+32,32)).convert('RGBA')).enhance(b)
                tile.alpha_composite(side.transform(tile.size,Image.Transform.AFFINE,c))
            y,x=divmod(keys.index(key),26)
            sprite.paste(tile,(x*128,y*144))
    sprite.save(atlas)
    manifest=data/'source-manifest.json'
    manifest.write_bytes(manifest.read_bytes().replace(original.encode(),hashlib.sha256(atlas.read_bytes()).hexdigest().encode()))
