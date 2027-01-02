// Rate concessions are derived from authoritative elections / CEO handovers, never cosmetic ranks.
export async function refinanceConcession(central,bank,account,user,principal,now,loans){
 if(!central||loans.some(l=>Number(l.created_at)>=now))return null;
 const rows=async(sql,args)=>(await central.prepare(sql).bind(...args).all()).results||[];
 let event;
 if(['person','house','office'].includes(account.kind)){
  const terms=await rows("SELECT id,office,faction,starts_at,expires_at FROM political_office_terms WHERE user_id=? AND outcome='winner' AND starts_at<=? AND expires_at>? ORDER BY starts_at DESC LIMIT 20",[user.id,now,now]);
  event=terms.find(t=>loans.every(l=>Number(l.created_at)<Number(t.starts_at))&&(account.kind==='person'||account.kind==='house'&&t.faction===account.external_key&&['house_leader','reverent_mother'].includes(t.office)||account.kind==='office'&&(account.external_key==='emperor'?t.office==='emperor':account.external_key==='leader:'+t.faction)));
  if(event)event={key:'elected:'+event.id+':'+account.client_number,label:'Elected-office refinancing',annualBps:account.kind==='person'?Number((839n*(principal<500000n?principal:500000n)+1200n*(principal>500000n?principal-500000n:0n)+principal-1n)/principal):350,limit:account.kind==='person'?'5000.00':null};
 }else if(account.kind==='company'){
  const events=await rows("SELECT e.id,e.details_json,e.created_at FROM corrino_company_events e JOIN corrino_companies c ON c.id=e.company_id WHERE e.company_id=? AND e.action='appoint-ceo' AND c.ceo_account_id=? AND c.status='active' ORDER BY e.created_at DESC LIMIT 20",[account.external_key,user.id]);
  const change=events.find(e=>{let d;try{d=JSON.parse(e.details_json);}catch{return false;}return d.ceoId===user.id&&d.previousCeoId&&d.previousCeoId!==user.id&&loans.every(l=>Number(l.created_at)<Number(e.created_at));});
  if(change)event={key:'ceo:'+change.id+':'+account.client_number,label:'Company handover refinancing',annualBps:450,limit:null};
 }
 if(!event||await bank.first('SELECT loan_id FROM pb_credit_concessions WHERE event_key=?',[event.key]))return null;return {eventKey:event.key,label:event.label,annualBps:event.annualBps,discountedPrincipalLimit:event.limit};
}
