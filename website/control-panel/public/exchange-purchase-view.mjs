const el=(tag,text)=>{const n=document.createElement(tag);if(text!==undefined)n.textContent=text;return n;};
const minor=text=>{const m=/^(\d{1,7})(?:\.(\d{1,2}))?$/.exec(String(text).trim());return m?Number(m[1])*100+Number((m[2]||'').padEnd(2,'0')):0;};
export function purchaseControls(row,{fetcher=fetch,onPurchased=()=>{}}={}){
 const box=el('section'),amount=el('input'),resale=el('input'),quantityLabel=el('label','Quantity'),resaleLabel=el('label','Resale unit price · DM'),note=el('p','Buy delivers in game. Buy & relist publishes the purchased stock immediately, without a second physical copy. A resale is not guaranteed; any origin levy applies when it sells.');
 amount.type='number';amount.min='1';amount.max=String(Math.min(64,row.quantity));amount.step='1';amount.value='1';resale.type='number';resale.min=(Number(row.price)+.01).toFixed(2);resale.step='.01';resale.placeholder='Your higher asking price';quantityLabel.append(amount);resaleLabel.append(resale);note.setAttribute('role','status');box.append(quantityLabel,resaleLabel,note);
 let checkout=null,busy=false,done=false;const actions=[];
 function reset(){if(checkout?.sent||done)return;checkout=null;for(const [b,label]of actions)b.textContent=label;}
 for(const [action,label]of [['buy','Buy item'],['buy_resell','Buy & relist']]){
  const b=el('button',label);b.type='button';
  b.onclick=async()=>{
   if(busy||done)return;
   if(!checkout||checkout.input.action!==action){
    if(checkout?.sent)return;
    const quantity=Number(amount.value),resalePriceMinor=minor(resale.value),priceMinor=minor(Number(row.price).toFixed(2));
    if(!priceMinor||!Number.isInteger(quantity)||quantity<1||quantity>Math.min(64,row.quantity)||action==='buy_resell'&&(resalePriceMinor<=priceMinor||resalePriceMinor>100000000)){note.textContent='Choose an available quantity and a higher resale unit price (maximum 1,000,000 DM).';return;}
    reset();checkout={input:{action,requestId:crypto.randomUUID(),listingId:String(row.id),amount:quantity,priceMinor,confirmed:true,...(action==='buy_resell'?{resalePriceMinor}:{})},sent:false};
    note.textContent='Pay '+(quantity*priceMinor/100).toFixed(2)+' DM now for '+quantity+' item(s).'+(action==='buy_resell'?' Relist at '+(resalePriceMinor/100).toFixed(2)+' DM each; proposed gross proceeds '+(quantity*resalePriceMinor/100).toFixed(2)+' DM before any levy. This is an asking price, not guaranteed profit.':' Delivery remains owed until collected in game.');b.textContent='Confirm '+label.toLowerCase();return;
   }
   busy=true;checkout.sent=true;amount.disabled=resale.disabled=true;for(const [button]of actions)button.disabled=true;
   try{
    const response=await fetcher('/api/exchange/purchase',{method:'POST',credentials:'same-origin',headers:{'Content-Type':'application/json'},body:JSON.stringify(checkout.input)}),result=await response.json();
    if(!response.ok||result.ok!==true)throw Error(result.message||'Purchase could not be confirmed. Retry the same reference.');
    const expected=checkout.input,valid=result.id===expected.requestId&&result.quantity===expected.amount&&result.totalMinor===expected.amount*expected.priceMinor&&(action==='buy_resell'?result.state==='relisted'&&/^[1-9]\d{0,17}$/.test(result.resaleListingId)&&result.resalePriceMinor===expected.resalePriceMinor:['queued','delivered'].includes(result.state));
    if(!valid)throw Error('The purchase response needs verification. Retry the same reference; do not make another purchase.');
    done=true;note.textContent=action==='buy_resell'?'Purchased and relisted as #'+result.resaleListingId+'. No physical duplicate was delivered.':'Purchased. Collect your paid items through the in-game Exchange.';b.textContent=action==='buy_resell'?'Relisted':'Purchased';onPurchased(result);
   }catch(error){note.textContent=error.message;b.disabled=false;b.textContent='Retry same purchase';}finally{busy=false;}
  };actions.push([b,label]);box.append(b);
 }
 amount.oninput=resale.oninput=reset;return box;
}
