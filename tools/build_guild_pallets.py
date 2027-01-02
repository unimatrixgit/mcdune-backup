"""Render side and top faces of 64-block and 16-block Spacing Guild pallets."""
import random
from pathlib import Path
from PIL import Image,ImageDraw

palette = dict(dark_oak='53361f',pale_oak='e5e0cc',oak='c59a5f',spruce='84552d',birch='e8cd90',jungle='b97651',acacia='ce6337',mangrove='9c3833',cherry='f5aeac',bamboo='ddbe54',crimson='943c65',warped='328984',iron='d7dce0',copper='d57b4e',gold='ffd146',redstone='e81c16',diamond='47efdf',emerald='27cb60',lapis='2f61cc',coal='343538',netherite='574853',amethyst='9566d0',quartz='f3e8cd',tin='9caec2',deepslate='4c4952',blackstone='392f42',tuff='686f65',granite='a4624d',diorite='d4cfce',calcite='e7e4dc',prismarine='4caa9d',obsidian='2a164b',red_sandstone='bd622e',sandstone='dfc68b',end_stone='d8d498',nether='762c31',basalt='504e54',mud='76503d',grass='719940',dirt='885532',podzol='9f5d24',mycelium='84677a',dripstone='a57859')
dyes=dict(zip('white orange magenta light_blue yellow lime pink gray light_gray cyan purple blue brown green red black'.split(),
              'ececec f07818 b741be 40b5db f7cb36 82be25 ec86a4 44484c 9ea19b 14969c 8037b5 4046a0 865831 597c27 b33329 252329'.split()))
bulk_colors={'raw_tin_block':'798f95','gravel':'918887','clay_ball':'9eaabe','bricks':'b96348','sand':'e6d49b','red_sand':'c86a32','terracotta':'ae6147','glass':'b3dddf','tinted_glass':'574f6a','glass_pane':'b3dddf'}
for suffix in ('wool','concrete','concrete_powder','terracotta','glazed_terracotta','stained_glass','stained_glass_pane'):
    for dye,rgb in dyes.items():
        bulk_colors[dye+'_'+suffix]=rgb

def render(name,kind):
    rng=random.Random(name)
    color=next((v for k,v in palette.items() if k in name),'858584')
    block=name.split(':')[-1]
    color=bulk_colors.get(block,color)
    if block.endswith('terracotta') and 'glazed' not in block:
        color=''.join('%02x'%round(int(color[i:i+2],16)*.65+int('ad6147'[i:i+2],16)*.35) for i in [0,2,4])
    def shade(t):
        return tuple(min(255,round(int(color[i:i+2],16)*t)) for i in [0,2,4])
    im=Image.new('RGB',(64,32),'#342522')
    d=ImageDraw.Draw(im)
    for x0 in [0,32]:
        log=kind=='timber' and not any(k in name for k in ['planks','mosaic']) and x0==0
        w,h=(9,8) if log else (14,5) if kind=='timber' else (14,12) if kind=='mineral' else (9,8)
        if block=='bricks':
            w,h=9,5
        if block.endswith('glass_pane'):
            w=4
        for y in range(2,26,h):
            for x in range(x0+2-(4 if block=='bricks' and (y//h)%2 else 0),x0+29,w):
                right,bottom=x+w-2,y+h-2
                if block=='bricks':
                    x=max(x0,x);right=min(x0+31,right)
                d.rectangle((x,y,right,bottom),shade(rng.uniform(.78,1.05)))
                d.line([(x,bottom),(x,y),(right,y)],shade(1.3))
                d.line([(right,y+1),(right,bottom),(x+1,bottom)],shade(.58))
                if log:
                    d.rectangle((x+1,y+1,x+6,y+5),shade(1.25),shade(.81))
                    d.rectangle((x+3,y+2,x+4,y+3),shade(.78))
                elif kind=='mineral':
                    d.line((x+2,y+7,x+7,y+2),shade(1.45),2)
                for _ in range(5):
                    a,b=rng.randint(x+1,right-1),rng.randint(y+1,bottom-1)
                    d.line((a,b,min(right-1,a+(3 if kind=='timber' else 0)),b),shade(rng.uniform(.65,1.25)))
                if block not in bulk_colors:
                    continue
                if block=='clay_ball':
                    d.rectangle((x,y,right,bottom),shade(.45))
                    d.ellipse((x,y,right,bottom),shade(.95),shade(.63))
                    d.line((x+2,y+2,x+4,y+1),shade(1.38))
                elif 'glass' in block:
                    d.line((x+1,y+4,min(x+4,right),y+1),'#efffff')
                    d.line((right,y,right,bottom),shade(1.6))
                elif 'glazed' in block:
                    d.polygon([(x+3,y+1),(x+6,y+3),(x+3,y+5),(x+1,y+3)],'#f1cf89',shade(.5))
                elif block.endswith('wool'):
                    for j in (2,4):
                        d.line((x+1,y+j,x+6,y+j),shade(1.23))
                elif block.endswith(('powder','sand','gravel')):
                    for _ in range(12):
                        d.point((rng.randint(x+1,right-1),rng.randint(y+1,bottom-1)),shade(rng.uniform(.65,1.55)))
        if kind=='mineral' and block.removeprefix('raw_') in ('iron_block','gold_block','copper_block','tin_block'):
            from metal_faces import face
            metal=block.removeprefix('raw_').split('_')[0]
            panel=face(metal,block.startswith('raw_')).resize((13,11),Image.Resampling.NEAREST)
            for x in (2,16):
                for y in (2,14):
                    im.paste(panel,(x0+x,y))
        for y in [0,26,30]:
            d.rectangle((x0,y,x0+31,y+1),'#915c35')
            d.line((x0,y,x0+31,y),'#e2af6c')
        for x in [x0+4,x0+25]:
            d.rectangle((x,0,x+2,29),'#27343c')
            d.line((x+1,0,x+1,28),'#869295')
            d.point((x+1,26),'#fff4c0')
        d.polygon([(x0+15,19),(x0+20,23),(x0+15,27),(x0+10,23)],'#d39a45','#382823')
        d.rectangle((x0+14,22,x0+16,24),shade(.72))
    return im

if __name__=='__main__':
    for line in Path('DuneChest/src/main/resources/guild-freight.tsv').read_text(encoding='utf8').splitlines():
        key,_,kind=line.split('\t')
        if kind in ('timber','mineral','masonry'):
            render(key,kind).save(Path('network/resource-pack/guild-freight')/(key.replace(':','_')+'.png'))
