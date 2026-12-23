// Abstract strategic provinces, deliberately unrelated to Minecraft coordinates.
// Fixed slots keep borders still when the protected final province is revealed.
export function warProvinceGeometry(count){
 if(!Number.isInteger(count)||count<1||count>500)throw TypeError('Invalid province count');
 const columns=Math.ceil(Math.sqrt(count*1.8)),rows=Math.ceil(count/columns);
 const points=Array.from({length:count},(_,i)=>{
  const x=i%columns,y=Math.floor(i/columns),noise=n=>((Math.imul(n+17,1103515245)>>>0)%997)/997;
  return {x:1000*(x+.3+.4*noise(i))/columns,y:560*(y+.3+.4*noise(i+count))/rows};
 });
 return points.map((point,index)=>{
  let polygon=[[0,0],[1000,0],[1000,560],[0,560]];
  for(let j=0;j<points.length&&polygon.length;j++){
   if(j===index)continue;
   const other=points[j],a=other.x-point.x,b=other.y-point.y,c=(other.x**2+other.y**2-point.x**2-point.y**2)/2;
   const clipped=[];
   for(let k=0;k<polygon.length;k++){
    const p=polygon[k],q=polygon[(k+1)%polygon.length],dp=a*p[0]+b*p[1]-c,dq=a*q[0]+b*q[1]-c;
    if(dp<=0)clipped.push(p);
    if((dp<=0)!==(dq<=0)){const t=dp/(dp-dq);clipped.push([p[0]+t*(q[0]-p[0]),p[1]+t*(q[1]-p[1])]);}
   }
   polygon=clipped;
  }
  return {slot:index,x:point.x,y:point.y,path:polygon.map((p,i)=>(i?'L':'M')+p.map(n=>n.toFixed(2)).join(',')).join(' ')+' Z'};
 });
}
