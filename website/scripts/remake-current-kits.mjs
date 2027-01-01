import {pathToFileURL} from 'node:url';
import {mkdir,writeFile} from 'node:fs/promises';
import {randomUUID} from 'node:crypto';
import {remakeKitEquipment,validateKitEquipment} from '../control-panel/public/kit-design-model.mjs';

const json=value=>typeof value==='string'?JSON.parse(value):value;
export function remadeEquipment(row){
 return remakeKitEquipment({name:row.name||row.kit_name,quality:row.quality||'legendary',office:row.office_key,factionId:row.faction_id,lore:json(row.lore_json||'[]'),itemNames:json(row.item_names_json||'{}')});
}

async function main(apply){
 const mysql=(await import('mysql2/promise')).default;
 const db=await mysql.createConnection({user:'root',socketPath:'/var/run/mysqld/mysqld.sock'});
 try{
  await db.beginTransaction();
  const backup={blueprints:[],clan:[],office:[]},plans=[];
  for(const [table,key] of [['site_kit_blueprints','blueprints'],['site_clan_kit_designs','clan']]){
   const [rows]=await db.query('SELECT b.*,e.blueprint_version equipment_version,e.equipment_json FROM website.'+table+' b LEFT JOIN website.site_kit_equipment e ON e.kit_id=b.id FOR UPDATE');
   for(const row of rows){
    if(row.equipment_json){validateKitEquipment(json(row.equipment_json));if(Number(row.equipment_version)!==Number(row.version))throw Error('Equipment revision conflict; refresh before migration');continue;}
    const equipment=remadeEquipment(row);backup[key].push(row);plans.push({table,row,equipment});
   }
  }
  const [offices]=await db.query('SELECT * FROM dunegameplay.dune_office_kit_definitions FOR UPDATE');
  for(const row of offices){if(row.equipment_json){validateKitEquipment(json(row.equipment_json));continue;}backup.office.push(row);plans.push({table:'office',row,equipment:remadeEquipment(row)});}
  console.log(JSON.stringify({mode:apply?'apply':'plan',blueprints:backup.blueprints.length,clan:backup.clan.length,office:backup.office.length}));
  if(!apply){await db.rollback();return;}
  if(!plans.length){await db.rollback();return;}
  const directory='/mnt/HC_Volume_107481500/dunegit/migration-backups';await mkdir(directory,{recursive:true,mode:0o700});
  await writeFile(directory+'/kit-remake-'+Date.now()+'-'+randomUUID()+'.json',JSON.stringify(backup),{flag:'wx',mode:0o600});
  for(const {table,row,equipment} of plans){
   const version=Number(row.version)+1;
   if(table==='office'){
    const [result]=await db.query('UPDATE dunegameplay.dune_office_kit_definitions SET equipment_json=?,version=?,updated_at=? WHERE owner_uuid=? AND office_key=? AND term_id=? AND version=?',[JSON.stringify(equipment),version,Date.now(),row.owner_uuid,row.office_key,row.term_id,row.version]);
    if(result.affectedRows!==1)throw Error('Office revision conflict');
   }else{
    const [result]=await db.query('UPDATE website.'+table+' SET version=?,updated_at=? WHERE id=? AND version=?',[version,Date.now(),row.id,row.version]);if(result.affectedRows!==1)throw Error('Blueprint revision conflict');
    await db.query('INSERT INTO website.site_kit_equipment(kit_id,blueprint_version,equipment_json) VALUES(?,?,?)',[row.id,version,JSON.stringify(equipment)]);
    if(table==='site_kit_blueprints')await db.query('UPDATE website.site_kit_listings SET blueprint_version=?,version=version+1,updated_at=? WHERE blueprint_id=? AND blueprint_version=?',[version,Date.now(),row.id,row.version]);
    else await db.query('UPDATE website.site_clan_kits SET version=?,updated_at=? WHERE id=? AND version=?',[version,Date.now(),row.id,row.version]);
   }
   await db.query('INSERT INTO website.account_audit(id,actor_id,action,details,created_at) VALUES(?,?,?,?,?)',[randomUUID(),'00000000-0000-0000-0000-000000000000','kit-v3-remake',JSON.stringify({system:'verified-kit-migration',table,id:row.id||row.owner_uuid,office:row.office_key,from:Number(row.version),to:version,receiptsUnchanged:true}),Date.now()]);
  }
  await db.commit();console.log('Current kits remade; historical paid receipts unchanged.');
 }catch(error){await db.rollback();throw error;}finally{await db.end();}
}
if(process.argv[1]&&import.meta.url===pathToFileURL(process.argv[1]).href)void main(process.argv.includes('--apply')).catch(error=>{console.error('Kit remake stopped; transaction rolled back.',error.code||error.name);process.exitCode=1;});
