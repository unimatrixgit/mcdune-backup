import {defaultKitEquipment,remakeKitEquipment,validateKitEquipment} from './public/kit-design-model.mjs';

export async function kitEquipmentRegister(db,designs){
 if(!designs.length)return new Map();
 const {results}=await db.prepare('SELECT kit_id,blueprint_version,equipment_json FROM site_kit_equipment WHERE kit_id IN ('+designs.map(()=>'?').join(',')+')').bind(...designs.map(d=>d.id)).all();
 const rows=new Map(results.map(r=>[r.kit_id,r]));
 return new Map(designs.map(d=>{const row=rows.get(d.id);return[d.id,row&&Number(row.blueprint_version)===Number(d.version)?validateKitEquipment(JSON.parse(row.equipment_json)):remakeKitEquipment(d)];}));
}

// Called in the same transaction as the revision update and its audit event.
export async function saveKitEquipment(query,kitId,version,equipment,legacy){
 let saved=equipment;
 if(saved===undefined){const rows=await query('SELECT equipment_json FROM site_kit_equipment WHERE kit_id=? AND blueprint_version=?',[kitId,version-1]);saved=rows[0]?JSON.parse(rows[0].equipment_json):defaultKitEquipment(legacy);}
 saved=validateKitEquipment(saved);
 await query('INSERT INTO site_kit_equipment(kit_id,blueprint_version,equipment_json) VALUES(?,?,?) ON DUPLICATE KEY UPDATE blueprint_version=VALUES(blueprint_version),equipment_json=VALUES(equipment_json)',[kitId,version,JSON.stringify(saved)]);
 return saved;
}
