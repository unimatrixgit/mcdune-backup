"""Render honest before/after artwork contact sheets; not a Minecraft client screenshot."""
import argparse
import io
from pathlib import Path
import zipfile
from PIL import Image,ImageDraw,ImageFont
ROOT=Path(__file__).resolve().parents[1]
SAMPLES={
 'blocks':['stone','cobblestone','stone_bricks','mossy_stone_bricks','deepslate','andesite','granite','diorite','sand','red_sand','dirt','gravel','oak_planks','spruce_planks','birch_planks','dark_oak_planks','cherry_planks','warped_planks','oak_log','oak_log_top','furnace_front','furnace_front_on','furnace_side','furnace_top','crafting_table_top','redstone_lamp','redstone_lamp_on','diamond_ore','emerald_ore','iron_ore','copper_block','oxidized_copper','white_wool','red_wool','blue_wool','yellow_wool','grass_block_top','oak_leaves','glass','water_still'],
 'items':['iron_sword','diamond_sword','netherite_sword','wooden_pickaxe','iron_pickaxe','golden_axe','diamond_shovel','iron_helmet','diamond_chestplate','netherite_boots','leather_chestplate','bow','bow_pulling_2','crossbow_standby','crossbow_pulling_2','apple','bread','cooked_beef','carrot','bucket','water_bucket','lava_bucket','compass_00','compass_08','clock_00','clock_16','redstone','emerald','diamond','iron_ingot','gold_ingot','book','enchanted_book','potion','potion_overlay','ender_pearl','blue_dye','red_dye','green_dye','white_dye']}
def draw(client,output):
 output=Path(output);output.mkdir(parents=True,exist_ok=True)
 font=ImageFont.truetype(str(ROOT/'network/resource-pack/central/inputs/Poppins-Bold.ttf'),11)
 with zipfile.ZipFile(client) as archive:
  for group,names in SAMPLES.items():
   folder='block' if group=='blocks' else 'item';cols=5;cw=208;ch=114
   sheet=Image.new('RGB',(cols*cw,((len(names)+cols-1)//cols)*ch+40),(13,32,27));d=ImageDraw.Draw(sheet)
   d.text((12,10),group.upper()+': vanilla left / Dune right — artwork preview, not in-game',font=font,fill=(233,208,139))
   for i,name in enumerate(names):
    key=f'assets/minecraft/textures/{folder}/{name}.png';x=i%cols*cw;y=i//cols*ch+40
    images=(Image.open(io.BytesIO(archive.read(key))).convert('RGBA'),Image.open(ROOT/'network/resource-pack/vanilla-art/overlay'/key).convert('RGBA'))
    for j,image in enumerate(images):
     width=image.width;image=image.crop((0,0,width,min(image.height,width))).resize((76,76),Image.Resampling.NEAREST)
     sheet.paste(image,(x+12+j*92,y+4),image)
    d.text((x+8,y+82),name[:28],font=font,fill=(223,223,198))
   sheet.save(output/(group+'-comparison.png'))
  sheet=Image.new('RGB',(1040,590),(24,31,29));d=ImageDraw.Draw(sheet)
  d.text((12,8),'CHESTS + NATIVE TRIM QA — offline texture/composition preview, not in-game',font=font,fill=(233,208,139))
  keys=['normal','trapped','copper','copper_oxidized','ender']
  for i,name in enumerate(keys):
   key='assets/minecraft/textures/entity/chest/'+name+'.png'
   for j,image in enumerate((Image.open(io.BytesIO(archive.read(key))).convert('RGBA'),Image.open(ROOT/'network/resource-pack/vanilla-art/overlay'/key).convert('RGBA'))):
    image=image.resize((92,92),Image.Resampling.NEAREST);sheet.paste(image,(i*208+6+j*101,36),image)
   d.text((i*208+8,132),name+' UV: old / new',font=font,fill=(223,223,198))
  raw=Image.open(io.BytesIO(archive.read('assets/minecraft/textures/palettes/trim_base.png'))).convert('RGBA');keys=list(raw.getdata())
  for column,material in enumerate(('gold','diamond','redstone','amethyst')):
   palette=list(Image.open(io.BytesIO(archive.read('assets/minecraft/textures/palettes/trim/'+material+'.png'))).convert('RGBA').getdata())
   mapping={k[:3]:v[:3] for k,v in zip(keys,palette)}
   for row,kind in enumerate(('helmet','chestplate','leggings','boots')):
    base=Image.open(ROOT/f'network/resource-pack/vanilla-art/overlay/assets/minecraft/textures/item/iron_{kind}.png').convert('RGBA')
    trim=Image.open(io.BytesIO(archive.read(f'assets/minecraft/textures/trims/items/{kind}_trim.png'))).convert('RGBA').resize(base.size,Image.Resampling.NEAREST)
    trim.putdata([(*mapping.get(p[:3],p[:3]),p[3]) for p in trim.getdata()])
    result=Image.alpha_composite(base,trim).resize((80,80),Image.Resampling.NEAREST)
    x=column*208+24;y=170+row*100;sheet.paste(result,(x,y),result)
    d.text((x+85,y+18),material,font=font,fill=(223,223,198));d.text((x+85,y+36),kind,font=font,fill=(223,223,198))
  sheet.save(output/'special-sheets-and-trims.png')
if __name__=='__main__':
 parser=argparse.ArgumentParser(description=__doc__);parser.add_argument('--client',type=Path,required=True);parser.add_argument('--output',type=Path,required=True);args=parser.parse_args();draw(args.client,args.output)
