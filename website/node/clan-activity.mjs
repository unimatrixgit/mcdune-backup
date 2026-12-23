const name=value=>typeof value==='string'&&/^[a-z0-9_]{3,32}$/i.test(value)?value:null;
// Deliberately project a small member-visible subset, never the raw audit payload.
export function projectClanActivity(rows,clanId){
 const items=[];
 for(const row of rows){let detail;try{detail=JSON.parse(row.details);}catch{continue;}
  if(detail?.clanId!==clanId||!Number.isFinite(Number(row.created_at)))continue;
  const actor=name(row.actor_name),target=name(detail.target);let title,message;
  if(row.action==='clan-create'){title='A new banner';message=(actor||'The founder')+' established the clan.';}
  else if(row.action==='clan-review'&&detail.decision==='accept'&&target){title='Member joined';message=target+' joined the clan.';}
  else if(row.action==='clan-leave'&&actor){title='Member left';message=actor+' left the clan.';}
  else if(row.action==='clan-remove'&&target){title='Membership ended';message=target+' is no longer a clan member.';}
  else if(row.action==='clan-role'&&target&&['officer','member'].includes(detail.role)){title='Role updated';message=target+' is now '+(detail.role==='officer'?'an officer.':'a member.');}
  else if(row.action==='clan-transfer'&&target){title='Leadership changed';message=target+' became the clan owner.';}
  else if(row.action==='clan-motd'){title='Message of the day';message=detail.cleared?'The clan welcome message was cleared.':'The clan welcome message was updated.';}
  else if(row.action==='clan-edit'){title='Banner updated';message='The clan details were updated.';}
  else continue;
  items.push({title,message,createdAt:Number(row.created_at)});
 }
 return items.slice(0,5);
}
export async function readClanActivity(db,clanId){
 const rows=await db.prepare("SELECT e.action,e.details,e.created_at,a.username AS actor_name FROM account_audit e LEFT JOIN site_accounts a ON a.id=e.actor_id WHERE e.action IN ('clan-create','clan-review','clan-leave','clan-remove','clan-role','clan-transfer','clan-edit','clan-motd') AND e.details LIKE ? ORDER BY e.created_at DESC,e.id DESC LIMIT 30").bind('%"clanId":"'+clanId+'"%').all();
 return projectClanActivity(rows.results||[],clanId);
}
