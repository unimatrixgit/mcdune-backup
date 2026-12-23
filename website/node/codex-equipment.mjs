// Storage contract only. Equipment effects and kit-generation policy remain unchanged.
export const CODEX_EQUIPMENT_SCHEMA=`CREATE TABLE IF NOT EXISTS codex_equipment_metadata (
 instance_id CHAR(36) PRIMARY KEY,
 equipment_mark TINYINT NOT NULL DEFAULT 1 CHECK(equipment_mark BETWEEN 1 AND 14),
 rarity VARCHAR(16) NOT NULL DEFAULT 'common' CHECK(rarity IN ('common','uncommon','rare','very_rare','legendary')),
 enhancement_policy_version VARCHAR(64) NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4`;
const rarities=new Set(['common','uncommon','rare','very_rare','legendary']);
const uuid=v=>typeof v==='string'&&/^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(v);
export function codexEquipmentMetadata({equipmentMark=1,rarity='common',enhancementPolicyVersion=null}={}){
 if(!Number.isInteger(equipmentMark)||equipmentMark<1||equipmentMark>14||!rarities.has(rarity)||enhancementPolicyVersion!==null&&(typeof enhancementPolicyVersion!=='string'||!/^[a-z0-9][a-z0-9._-]{0,63}$/.test(enhancementPolicyVersion)))throw TypeError('Invalid J.A.R.V.I.S. equipment metadata');
 return {equipmentMark,rarity,enhancementPolicyVersion};
}
export async function initializeCodexEquipment(db){await db.query(CODEX_EQUIPMENT_SCHEMA);}
// Internal only: caller verifies the instance and domain authority, then uses its transaction.
// Separate metadata avoids treating future physical equipment as a consumable entitlement.
export async function insertCodexEquipment(tx,instanceId,metadata){
 if(!uuid(instanceId))throw TypeError('Invalid J.A.R.V.I.S. instance');const value=codexEquipmentMetadata(metadata);
 await tx.query('INSERT INTO codex_equipment_metadata(instance_id,equipment_mark,rarity,enhancement_policy_version) VALUES(?,?,?,?)',[instanceId,value.equipmentMark,value.rarity,value.enhancementPolicyVersion]);
 return value;
}
export async function readCodexEquipment(db,instanceId,{nativeRarity='common'}={}){
 if(!uuid(instanceId)||!rarities.has(nativeRarity))throw TypeError('Invalid J.A.R.V.I.S. equipment identity');
 const [row]=await db.query('SELECT equipment_mark,rarity,enhancement_policy_version FROM codex_equipment_metadata WHERE instance_id=?',[instanceId]);
 // Legacy equipment defaults to MK I, retaining its existing rarity, without migration.
 return row?codexEquipmentMetadata({equipmentMark:Number(row.equipment_mark),rarity:row.rarity,enhancementPolicyVersion:row.enhancement_policy_version}):codexEquipmentMetadata({rarity:nativeRarity});
}
