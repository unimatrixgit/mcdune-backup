const cache=new Map();
const colors={white:'#F9FFFE',orange:'#F9801D',magenta:'#C74EBD',light_blue:'#3AB3DA',yellow:'#FED83D',lime:'#80C71F',pink:'#F38BAA',gray:'#474F52',light_gray:'#9D9D97',cyan:'#169C9C',purple:'#8932B8',blue:'#3C44AA',brown:'#835432',green:'#5E7C16',red:'#B02E26',black:'#1D1D21'};
function texture(path){if(!cache.has(path))cache.set(path,new Promise((resolve,reject)=>{const image=new Image();image.onload=()=>resolve(image);image.onerror=()=>{cache.delete(path);reject(Error('Preview texture unavailable.'));};image.src='/kit-textures/'+path+'.png';}));return cache.get(path);}
function surface(w,h){const c=document.createElement('canvas');c.width=w;c.height=h;return c;}
function pixels(image){const c=surface(image.width,image.height),ctx=c.getContext('2d');ctx.drawImage(image,0,0);return ctx.getImageData(0,0,c.width,c.height);}
async function armorTexture(slot,trim){
 const layer=slot==='leggings'?'humanoid_leggings':'humanoid';
 const [base,pattern,original,target]=await Promise.all([texture('entity/equipment/'+layer+'/netherite'),texture('trims/entity/'+layer+'/'+trim.pattern),texture('trims/color_palettes/trim_palette'),texture('trims/color_palettes/'+trim.material+(trim.material==='netherite'?'_darker':''))]);
 const palette=pixels(original).data,replacement=pixels(target).data,map=new Map();
 for(let i=0;i<palette.length;i+=4)map.set(palette[i]+','+palette[i+1]+','+palette[i+2],[replacement[i],replacement[i+1],replacement[i+2]]);
 const data=pixels(pattern);
 for(let i=0;i<data.data.length;i+=4){const value=map.get(data.data[i]+','+data.data[i+1]+','+data.data[i+2]);if(value)for(let j=0;j<3;j++)data.data[i+j]=value[j];}
 const overlay=surface(pattern.width,pattern.height);overlay.getContext('2d').putImageData(data,0,0);
 const result=surface(base.width,base.height),ctx=result.getContext('2d');ctx.drawImage(base,0,0);ctx.drawImage(overlay,0,0);return result;
}
function tint(image,color){const data=pixels(image),rgb=color.match(/[a-f0-9]{2}/gi).map(v=>parseInt(v,16));for(let i=0;i<data.data.length;i+=4)for(let j=0;j<3;j++)data.data[i+j]=Math.round(data.data[i+j]*rgb[j]/255);const c=surface(image.width,image.height);c.getContext('2d').putImageData(data,0,0);return c;}
export function createKitTexturePreview(){
 const root=document.createElement('section'),canvas=surface(600,660),note=document.createElement('p'),controls=document.createElement('div');root.className='kit-texture-view';canvas.className='kit-armor-canvas';canvas.setAttribute('aria-label','Rotatable netherite armour preview');canvas.tabIndex=0;note.textContent='Drag to rotate · arrow keys turn the armour';controls.className='kit-preview-camera';root.append(canvas,controls,note);
 let angle=-.35,revision=0,images=null,bannerImage=null,current=null,pointer=null;
 for(const [text,delta] of [['↶',-.3],['Front',null],['↷',.3]]){const b=document.createElement('button');b.type='button';b.textContent=text;b.setAttribute('aria-label',delta===null?'Reset front view':delta<0?'Rotate left':'Rotate right');b.onclick=()=>{angle=delta===null?0:angle+delta;draw();};controls.append(b);}
 canvas.onpointerdown=e=>{pointer={id:e.pointerId,x:e.clientX};canvas.setPointerCapture(e.pointerId);};canvas.onpointermove=e=>{if(pointer?.id===e.pointerId){angle+=(e.clientX-pointer.x)*.012;pointer.x=e.clientX;draw();}};canvas.onpointerup=canvas.onpointercancel=()=>{pointer=null;};canvas.onkeydown=e=>{if(['ArrowLeft','ArrowRight','Home'].includes(e.key)){e.preventDefault();angle=e.key==='Home'?0:angle+(e.key==='ArrowLeft'?-.15:.15);draw();}};
 function draw(){
  if(!images)return;const ctx=canvas.getContext('2d');ctx.clearRect(0,0,600,660);ctx.imageSmoothingEnabled=false;
  const project=([x,y,z])=>{const rx=x*Math.cos(angle)+z*Math.sin(angle),rz=-x*Math.sin(angle)+z*Math.cos(angle);return [300+rx*16,260+y*16+rz*3.8,rz];};
  const faces=[];
  function cube(x,y,z,w,h,d,u,v,image,backing=true){
   const points=[[x,y,z],[x+w,y,z],[x+w,y+h,z],[x,y+h,z],[x,y,z+d],[x+w,y,z+d],[x+w,y+h,z+d],[x,y+h,z+d]];
   for(const [ids,uv,normal] of [ [[4,5,6,7],[u+d,v+d,w,h],[0,0,1]], [[1,0,3,2],[u+d+w+d,v+d,w,h],[0,0,-1]], [[0,4,7,3],[u,v+d,d,h],[-1,0,0]], [[5,1,2,6],[u+d+w,v+d,d,h],[1,0,0]], [[0,1,5,4],[u+d,v,w,d],[0,-1,0]] ]){
    const depth=normal[0]*-Math.sin(angle)+normal[2]*Math.cos(angle)-normal[1]*.24;if(depth<=0)continue;
    const p=ids.map(i=>project(points[i]));faces.push({p,uv,image,backing,depth:p.reduce((n,p)=>n+p[2],0)/4});
   }
  }
  cube(-4,-12,-4,8,8,8,0,0,images.helmet);
  cube(-4,-4,-2,8,12,4,16,16,images.chestplate);
  cube(-8,-4,-2,4,12,4,40,16,images.chestplate);cube(4,-4,-2,4,12,4,40,16,images.chestplate);
  cube(-4,8,-2,4,12,4,0,16,images.leggings);cube(0,8,-2,4,12,4,0,16,images.leggings);
  cube(-4.03,8,-2.03,4.06,12.03,4.06,0,16,images.boots,false);cube(-.03,8,-2.03,4.06,12.03,4.06,0,16,images.boots,false);
  faces.sort((a,b)=>a.depth-b.depth);
  for(const {p,uv,image,backing} of faces){const [a,b,,d]=p,[u,v,w,h]=uv;ctx.save();ctx.transform((b[0]-a[0])/w,(b[1]-a[1])/w,(d[0]-a[0])/h,(d[1]-a[1])/h,a[0],a[1]);if(backing){ctx.fillStyle='#19161e';ctx.fillRect(0,0,w,h);}ctx.drawImage(image,u,v,w,h,0,0,w,h);ctx.restore();}
  if(current?.banner.enabled&&bannerImage){ctx.fillStyle='#725735';ctx.fillRect(485,230,8,350);ctx.drawImage(bannerImage,493,235,90,180);}
 }
 async function update(equipment){current=equipment;const version=++revision;
  try{
   const values=await Promise.all(Object.entries(equipment.armor).map(async([slot,piece])=>[slot,await armorTexture(slot,piece.trim)]));
   let banner=null;if(equipment.banner.enabled){banner=surface(20,40);const c=banner.getContext('2d');c.fillStyle=colors[equipment.banner.base];c.fillRect(0,0,20,40);for(const layer of equipment.banner.patterns){const image=tint(await texture('entity/banner/'+layer.pattern),colors[layer.color]);c.drawImage(image,1,1,20,40,0,0,20,40);}}
   if(version!==revision)return;images=Object.fromEntries(values);bannerImage=banner;note.textContent='Drag to rotate · arrow keys turn the armour';draw();
  }catch(error){if(version===revision)note.textContent=error.message;}
 }
 return {element:root,update};
}
