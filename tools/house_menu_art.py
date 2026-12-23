"""Generate 32px pixel art for the House menus from recipe and world."""
import hashlib, json, random, re
from pathlib import Path
from PIL import Image, ImageDraw

root=Path('network/resource-pack/cooking-beta/overlay/assets/dunerealms')
source=Path('network/content-assets/cookbook/regional-cooking.json')
palette=dict(caladan='#4fb1c6',kaitain='#dbac47',sigma_draconis_iv='#71ada2',giedi_prime='#c44536',arrakis='#de8043')
def art(row):
    rng=random.Random(row['id'])
    cat=row['category']
    name=row['name'].lower()
    im=Image.new('RGBA',(32,32))
    draw=ImageDraw.Draw(im)
    dark='#2a1b22'
    rim=palette[row['world']]
    milk='#fff0cc'
    def rect(box,c,o=None):draw.rectangle(box,c,o)
    def oval(box,c,o=None):draw.ellipse(box,c,o)
    def poly(pts,c,o=dark):draw.polygon(pts,c,o)
    def tone(c,m):return tuple(min(255,int(int(c[i:i+2],16)*m)) for i in [1,3,5])
    def food(s):
        for pattern,c in [('chocolate|coffee|cocoa|malt|espresso|mocha|raktajino|blackbread|truffle|roast','#874528'),('strawberry|cherry|berry|beet|rose|red_grapes|tomato|pepper|wine|ruby','#ce3c51'),('sprout|lettuce|kelp|cabbage|salad|green|witloof|herb','#87ad45'),('cheese|butter|milk|curd|cream|flour|parmesan|ricotta|egg|cod','#ffdc91'),('fish|salmon|shrimp|lobster|ham|bacon|pork','#f58661'),('venison|beef|sausage|jerboa|hoglin|mutton|rabbit','#af5239'),('ice|snow|water|blue','#82d3df'),('oyster|mushroom|ashcap','#b89878')]:
            if re.search(pattern,s):return c
        return '#eda144'
    toppings=[food(i['id']) for i in row['inputs']]+['#53954a',milk]
    c=food(name)
    if row['kind'] in ('wine','vodka','beer','liqueur') or cat=='drinks':
        if row['kind']=='wine' and c=='#eda144':c='#a24465'
        x=rng.choice([5,7,8])
        poly([(12,5),(19,5),(19,10),(30-x,15),(30-x,27),(22,30),(10,30),(x,27),(x,15),(12,10)],'#a5c9c4')
        rect((12,1,19,5),'#a36133',dark);rect((10,5,21,7),rim,dark)
        rect((x+1,16,29-x,27),tone(c,.65));rect((x+2,15,27-x,25),c)
        rect((x+2,16,x+3,23),milk);rect((13,8,14,12),milk)
        poly([(16,15),(21,20),(16,25),(11,20)],rim)
        rect((15,19,17,21),rng.choice(toppings))
    elif cat in ('soups','coffee','spice','ingredients'):
        mug=cat=='coffee'
        if mug:
            c='#683727'
            oval((17,11,30,24),rim,dark);oval((20,14,27,21),(0,0,0,0),dark)
        l,r=(3,22) if mug else (2,29)
        poly([(l,12),(r,12),(r-3,24),(r-6,28),(l+6,28),(l+3,24)],tone(rim,.52))
        poly([(l+1,13),(r-3,13),(r-6,24),(l+5,24)],rim,None)
        rect((l+4,20,r-4,21),milk)
        oval((l,6,r,17),milk,dark);oval((l+2,8,r-2,15),c)
        for _ in range(7):
            x=rng.randint(l+4,r-6);y=rng.randint(10,13)
            rect((x,y,x+1,y+1),rng.choice(toppings if not mug else [milk,'#bf8151']))
        for x in [9,15]:
            draw.line([(x,5),(x+1,3),(x,1)],'#ffe1ac')
    elif cat=='baking' or 'loaf' in name or 'bread' in name:
        oval((2,6,29,26),'#964326',dark);oval((3,7,28,22),'#de8838')
        oval((5,8,25,18),'#fbbf58')
        for x in [9,15,21]:
            draw.line((x+2,10,x-2,16),'#a45027',3);draw.line((x+3,10,x-1,16),milk)
        for _ in range(9):
            x=rng.randint(6,24);y=rng.randint(17,21)
            rect((x,y,x+1,y),rng.choice(toppings))
    elif cat in ('desserts','christmas','cheese'):
        if cat=='cheese':c='#f6bc49'
        poly([(3,12),(17,4),(28,12),(28,23),(14,28),(3,23)],tone(c,.72))
        poly([(3,12),(14,16),(14,27),(3,23)],c)
        poly([(3,12),(17,4),(28,12),(14,17)],milk if cat!='cheese' else '#ffe78f')
        draw.line([(4,18),(14,22),(27,18)],milk,2)
        for x in [11,16,21]:
            y=rng.randint(9,12)
            oval((x-2,y-2,x+1,y+1),rng.choice(toppings) if cat!='cheese' else '#c67b28',dark)
    else:
        oval((1,9,30,28),tone(rim,.55),dark);oval((1,6,30,25),rim,dark)
        oval((3,8,28,23),milk);oval((5,10,26,21),'#bc8b62')
        for _ in range(18):
            x=rng.randint(6,22);y=rng.randint(10,17)
            oval((x,y,x+4,y+3),rng.choice(toppings))
        if cat=='meat' or cat=='seafood':
            if cat=='seafood':poly([(19,13),(27,8),(27,18)],c)
            oval((5,7,22,18),tone(c,.65),dark);oval((7,8,21,15),c)
            for x in [11,15,19]:draw.line((x,9,x-3,13),tone(c,.55),2)
        elif cat=='pasta':
            for y in range(9,18,3):draw.arc((7,y,22,y+4),0,330,'#ffda73',2)
    # Edible garnish or the little stamped wax seal on a bottle
    x=rng.randint(10,18);y=rng.randint(10,14)
    for dx in range(3):
        rect((x+dx,y,x+dx,y+1),tone(rng.choice(toppings),rng.uniform(.72,1.05)))
    return im

if __name__=='__main__':
    data=json.loads(source.read_bytes())
    for row in data['items']:
        key=row['id']
        if not key.startswith('house_menu_'):continue
        model='dunerealms:item/cooking/'+key
        art(row).save(root/f'textures/item/cooking/{key}.png')
        for path,obj in [(f'items/cooking/{key}.json',dict(model=dict(type='minecraft:model',model=model))),(f'models/item/cooking/{key}.json',dict(parent='minecraft:item/generated',textures=dict(layer0=model)))]:
            (root/path).write_bytes((json.dumps(obj)+'\n').encode())
