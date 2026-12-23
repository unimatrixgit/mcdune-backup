import {createHash,randomUUID} from 'node:crypto';
import {approvedForcedStart} from './election-rallies.mjs';
import {electionWindow} from '../control-panel/public/election-rules.mjs';
import {ELECTIONS} from '../control-panel/public/political-catalog.mjs';
import {JarvisError} from './jarvis-listings.mjs';
export const CAMPAIGN_RATES=Object.freeze({clan_delegate:10000,house:25000,bene:25000,church:25000,guild:25000,imperial:100000});
export function campaignDestination(kind,faction){const election=ELECTIONS.find(e=>e.kind===kind&&e.faction===faction);return 'https://www.dunerealms.com/government.html#directory/'+(election?'candidates-'+election.id:'all-applications');}
export const CAMPAIGN_SCHEMA=[
 `CREATE TABLE IF NOT EXISTS jarvis_campaign_bookings(id CHAR(36) PRIMARY KEY,request_id CHAR(36) NOT NULL UNIQUE,actor_id CHAR(36) NOT NULL,application_id CHAR(36) NOT NULL,kind VARCHAR(16) NOT NULL,faction VARCHAR(32) NOT NULL,election_start BIGINT NOT NULL,placement VARCHAR(16) NOT NULL,title VARCHAR(100) NOT NULL,message TEXT NOT NULL,price_minor BIGINT NOT NULL,fingerprint CHAR(64) NOT NULL,state VARCHAR(16) NOT NULL,created_at BIGINT NOT NULL) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4`,
 `CREATE TABLE IF NOT EXISTS jarvis_campaign_hours(slot_key VARCHAR(120) NOT NULL,starts_at BIGINT NOT NULL,booking_id CHAR(36) NOT NULL,PRIMARY KEY(slot_key,starts_at),INDEX campaign_hours_booking(booking_id,starts_at)) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4`
];
const uuid=v=>typeof v==='string'&&/^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(v);
export function campaignQuote(application,input,now=Date.now(),approvedStart=null){
 if(!application||application.status!=='submitted'||!Object.hasOwn(CAMPAIGN_RATES,application.kind))throw new JarvisError('A submitted candidature is required.',403);
 const start=Number(application.election_start);electionWindow(application.kind,new Date(start).toISOString(),now,approvedStart);
 if(!['standard','featured'].includes(input?.placement)||!Array.isArray(input.hours)||!input.hours.length||input.hours.length>168)throw new JarvisError('Choose hourly campaign slots.');
 const channels=input.channels||[];if(!Array.isArray(channels)||channels.length>2||new Set(channels).size!==channels.length||channels.some(c=>!['boards','discord'].includes(c)))throw new JarvisError('Choose valid promotion channels.');
 const hours=input.hours.map(v=>typeof v==='number'?v:Date.parse(v));
 if(new Set(hours).size!==hours.length||hours.some(v=>!Number.isSafeInteger(v)||v%3600000||v<start-7*86400000||v>=start||v<Math.ceil(now/3600000)*3600000))throw new JarvisError('Choose future whole hours within the seven-day campaign window.');
 hours.sort((a,b)=>a-b);const unitPriceMinor=CAMPAIGN_RATES[application.kind]*(input.placement==='featured'?1.5:1);
 return {hours,unitPriceMinor,promotionMinor:channels.length*2500,totalMinor:unitPriceMinor*hours.length+channels.length*2500,slotKey:application.kind+':'+application.faction+':'+start};
}
export function createElectionCampaigns(central,bank,{reserveFee,clock=Date.now,edition,promotionChannels=[]}={}){
 const candidate=async(actor,id)=>{
  const row=await central.prepare("SELECT p.*,a.username,COALESCE(a.display_name,a.username) candidate_name FROM political_applications p JOIN site_accounts a ON a.id=p.user_id JOIN site_game_links l ON l.user_id=p.user_id AND LOWER(l.minecraft_uuid)=p.player_uuid WHERE p.id=? AND p.user_id=? AND p.status='submitted' AND a.password_hash NOT LIKE '!%' AND a.role NOT IN ('official_account','memorial')").bind(id,actor.id).first();
  if(!row)throw new JarvisError('Your current linked candidature is required.',403);return row;
 };
 return {
  async context(actor,applicationId){
   const application=await candidate(actor,applicationId),start=Number(application.election_start);
   const occupied=await bank.query("SELECT h.starts_at FROM jarvis_campaign_hours h JOIN jarvis_campaign_bookings b ON b.id=h.booking_id WHERE b.kind=? AND b.faction=? AND b.election_start=? AND b.placement='featured' AND b.state='booked' ORDER BY h.starts_at",[application.kind,application.faction,start]);
   const bookings=await bank.query('SELECT id,placement,title,price_minor,state,created_at FROM jarvis_campaign_bookings WHERE actor_id=? AND application_id=? ORDER BY created_at DESC',[actor.id,applicationId]);
   return {application:{id:application.id,reference:application.public_id,kind:application.kind,faction:application.faction,start,candidate:application.candidate_name},window:{opensAt:start-7*86400000,closesAt:start},promotionChannels,promotionFeeMinor:2500,rates:{standard:CAMPAIGN_RATES[application.kind],featured:CAMPAIGN_RATES[application.kind]*1.5},occupied:occupied.map(r=>Number(r.starts_at)),bookings:bookings.map(b=>({...b,priceMinor:Number(b.price_minor)}))};
  },
  async book(actor,input){
   if(!Array.isArray(input?.hours)||!uuid(actor?.id)||!uuid(input?.applicationId)||!uuid(input.requestId)||input.confirmed!==true||typeof input.title!=='string'||!input.title.trim()||input.title.trim().length>100||typeof input.message!=='string'||input.message.length>1000||/[\x00-\x1f\x7f]/.test(input.title)||/[\x00-\x08\x0b\x0c\x0e-\x1f\x7f]/.test(input.message))throw new JarvisError('Review your campaign and confirm the booking.');
   if(input.channels!==undefined&&!Array.isArray(input.channels))throw new JarvisError('Choose valid promotion channels.');
   const title=input.title.trim(),message=input.message.trim(),fingerprint=createHash('sha256').update(JSON.stringify([actor.id,input.applicationId,input.placement,[...input.hours].sort(),title,message,input.sourceAccount,input.expectedTotalMinor,[...(input.channels||[])].sort()])).digest('hex');
   return bank.transaction(async tx=>{
    const previous=await tx.first('SELECT * FROM jarvis_campaign_bookings WHERE request_id=? FOR UPDATE',[input.requestId]);
    if(previous){if(previous.fingerprint!==fingerprint||previous.actor_id!==actor.id)throw new JarvisError('Booking reference already used.',409);return {id:previous.id,replayed:true};}
    if((input.channels||[]).some(c=>!promotionChannels.includes(c)))throw new JarvisError('A selected promotion channel is unavailable. No charge was made.',503);
    const application=await candidate(actor,input.applicationId),approved=await approvedForcedStart(central,application.kind,application.election_start),quote=campaignQuote(application,input,clock(),approved?Number(application.election_start):null);
    if(input.expectedTotalMinor!==quote.totalMinor)throw new JarvisError('The campaign price changed. Review the quote.',409);
    const id=randomUUID(),now=clock();
    await tx.query("INSERT INTO jarvis_campaign_bookings(id,request_id,actor_id,application_id,kind,faction,election_start,placement,title,message,price_minor,fingerprint,state,created_at) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,'booked',?)",[id,input.requestId,actor.id,application.id,application.kind,application.faction,application.election_start,input.placement,title,message,quote.totalMinor,fingerprint,now]);
    for(const hour of quote.hours)try{await tx.query('INSERT INTO jarvis_campaign_hours(slot_key,starts_at,booking_id) VALUES(?,?,?)',[input.placement==='featured'?quote.slotKey:id,hour,id]);}catch(error){if(error.code==='ER_DUP_ENTRY'||/UNIQUE constraint/.test(error.message))throw new JarvisError('Another candidate reserved one of these hours. Refresh availability.',409);throw error;}
    const origin=await edition();
    await tx.query("INSERT INTO jarvis_listings(id,request_id,actor_id,organisation_kind,organisation_id,definition_id,title,message,organisation_name,world_name,fee_minor,release_stage,release_version,season_id,rarity,state,revision,fingerprint,created_at,updated_at) VALUES(?,?,?,'politics',?,'campaign',?,?,?,'Election campaign',?,?,?,?,'common','open',1,?,?,?)",[id,input.requestId,actor.id,application.faction,title,message,application.candidate_name||application.username||application.public_id,quote.totalMinor,origin.stage,origin.version,origin.season,fingerprint,now,now]);
    for(const channel of input.channels||[])await tx.query("INSERT INTO jarvis_promotion_jobs(id,listing_id,channel,state,next_attempt,created_at) VALUES(?,?,?,'queued',?,?)",[randomUUID(),id,channel,quote.hours[0],now]);
    await reserveFee(tx,{actor,sourceAccount:input.sourceAccount,amountMinor:quote.totalMinor,requestId:input.requestId,listingId:id,title,purpose:'Election campaign'});
    return {id,replayed:false,totalMinor:quote.totalMinor,hours:quote.hours};
   });
  },
  async browse(){
   const now=clock();const rows=await bank.query("SELECT b.*,h.starts_at FROM jarvis_campaign_bookings b JOIN jarvis_campaign_hours h ON h.booking_id=b.id WHERE b.state='booked' AND h.starts_at<=? AND h.starts_at+3600000>? AND b.election_start>? ORDER BY (b.placement='featured') DESC,b.created_at,b.id",[now,now,now]);
   const output=[];for(const row of rows){const actor={id:row.actor_id};let application;try{application=await candidate(actor,row.application_id);}catch{continue;}output.push({id:row.id,type:'campaign',category:'politics',title:row.title,description:row.message,owner:application.candidate_name,subtitle:application.faction+' · '+application.public_id,featured:row.placement==='featured',election:row.kind,faction:row.faction,createdAt:Number(row.created_at),expiresAt:Number(row.starts_at)+3600000,applicationReference:application.public_id,image:'https://www.dunerealms.com/assets/exchange-political-positions-v1.png',url:campaignDestination(row.kind,row.faction)});}return output;
  }
 };
}
