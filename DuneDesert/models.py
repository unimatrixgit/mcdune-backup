"""Original block geometry for the Arrakis pack overlay."""
import json
from pathlib import Path
root=Path(__file__).resolve().parents[1]/"network/resource-pack/ornithopters/overlay/assets/dunerealms"
parts=[]
def box(tex,x,y,z,w,h,d):
    parts.append({"from":[x,y,z],"to":[x+w,y+h,z+d],"faces":{side:{"texture":"#"+tex,"uv":[0,0,16,16]} for side in "up down north south east west".split()}})
def save(name,scale):
    textures={e["faces"]["up"]["texture"][1:] for e in parts}
    assert all(-16<=a<b<=32 for e in parts for a,b in zip(e["from"],e["to"]))
    display={k:{"scale":[scale]*3} for k in ["gui","firstperson_righthand","thirdperson_righthand","ground"]}
    display["gui"]["rotation"]=[25,210,0]
    model={"textures":{t:"minecraft:block/"+t for t in sorted(textures)},"elements":parts,"display":display}
    model["textures"]["particle"]=next(iter(model["textures"].values()))
    for folder,data in [("models/item",model),("items",{"model":{"type":"minecraft:model","model":"dunerealms:item/"+name}})]:
        path=root/folder/(name+".json")
        path.parent.mkdir(exist_ok=True,parents=True)
        path.write_text(json.dumps(data,separators=(",",":"))+"\n")
    parts.clear()
dark="gray_concrete"
brass="cut_copper"
ivory="sandstone_top"
blue="oxidized_copper"
light="sea_lantern"
box(dark,-.2,0,-1,16.4,15,18)
box(ivory,0,2,-2,16,11,20)
box(blue,1,6,-5,14,6,3)
box(dark,7.5,6,-5.1,1,6,3)
box(brass,0,12,-5.5,16,1,4)
box(dark,2,3,-4,12,3,3)
box(ivory,1,13,-1,14,3,18)
box(blue,6,16,-1,4,.1,18)
for x in [0,14]:
    box(light,x,4,-4.2,2,1,3)
    box(brass,x,-1,0,2,16,2)
    box(brass,x,-1,14,2,16,2)
    box(dark,x,-3,1,2,2,14)
for x in [-12,19]:
    for z in [-6,12]:
        box(dark,x+4 if x<0 else 15,6,z+3,10,3,4)
        box(brass,x,4,z,9,7,10)
        box(dark,x-.2,5,z-.2,9.4,4,10.4)
        box(blue,x+1,11,z+1,7,1,8)
        box(dark,x+2,12,z+2,5,.25,6)
        for k in range(3):box(ivory,x+2,12.25,z+2+k*2,5,.25,.6)
        box("shroomlight",x+1,3,z+1,7,1,8)
        box(light,x+3,6,z-.4,3,1,1)
save("carryall",.38)
def bag(x,y,z,s):
    def part(t,a,b,c,w,h,d):box(t,x+a*s,y+b*s,z+c*s,w*s,h*s,d*s)
    part("brown_terracotta",1,1,4,12,10,8)
    part("terracotta",2,0,5,10,12,6)
    part("brown_wool",0,3,5,14,6,6)
    part(dark,3,12,5,8,1,6)
    part(brass,4,13,6,6,2,4)
    for a in [2,10]:part("stripped_dark_oak_log",a,1,3.8,2,10,8.4)
    for c in [3.4,12]:
        part(brass,5,4,c,4,4,.6)
        part(blue,6,5,c-.1,2,2,.8)
        part(blue,6.5,7,c-.1,1,1,.8)
bag(1,0,0,1)
save("water_pouch",1)
box("sandstone",-2,0,1,20,3,14)
box("chiseled_sandstone",2,3,11,12,10,3)
box(blue,7,5,10.6,2,7,1)
for x in [0,9]:bag(x,3,1,.5)
save("deathstill",.75)

icon=root/'items/crafting/stone_burner.json'
icon.parent.mkdir(exist_ok=True)
icon.write_text(json.dumps({'model':{'type':'minecraft:model','model':'minecraft:item/echo_shard'}})+'\n')
