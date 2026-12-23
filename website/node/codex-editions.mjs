import {validateCodeEdition} from '../control-panel/public/codex-code-format.mjs';
export const CODEX_EDITION_SCHEMA=`CREATE TABLE IF NOT EXISTS codex_instance_editions(instance_id CHAR(36) PRIMARY KEY,release_stage VARCHAR(8) NOT NULL,release_version VARCHAR(16) NOT NULL,season_id VARCHAR(8) NOT NULL,recorded_at BIGINT NOT NULL,legacy_baseline TINYINT NOT NULL DEFAULT 0) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4`;
export async function initializeCodexEditions(db){await db.query(CODEX_EDITION_SCHEMA);}
export function createCodexEditions(db,{edition,resolveEdition=null,clock=Date.now}={}){
 const current=validateCodeEdition(edition);
 const values=row=>({stage:row.release_stage,version:row.release_version,season:row.season_id,legacyBaseline:!!row.legacy_baseline});
 return Object.freeze({
  async current(){return validateCodeEdition(resolveEdition?await resolveEdition():edition);},
  async record(tx,id,issuedEdition){const current=validateCodeEdition(issuedEdition||edition);await tx.query('INSERT INTO codex_instance_editions(instance_id,release_stage,release_version,season_id,recorded_at,legacy_baseline) VALUES(?,?,?,?,?,0)',[id,current.stage,current.version,current.season,clock()]);},
  async read(id,tx=db){const [row]=await tx.query('SELECT release_stage,release_version,season_id,legacy_baseline FROM codex_instance_editions WHERE instance_id=?',[id]);if(!row)throw Error('Code edition is unavailable');return values(row);},
  async forAccount(accountId){const rows=await db.query('SELECT e.* FROM codex_instance_editions e JOIN organisation_keys k ON k.id=e.instance_id WHERE k.account_id=?',[accountId]);return new Map(rows.map(row=>[row.instance_id,values(row)]));},
  async backfill(){
   // First registration of old records is labelled as a baseline, never an invented earlier release.
   // The primary key retains each instance's original edition on later deployments/seasons.
   await db.query('INSERT IGNORE INTO codex_instance_editions(instance_id,release_stage,release_version,season_id,recorded_at,legacy_baseline) SELECT id,?,?,?, ?,1 FROM organisation_keys',[current.stage,current.version,current.season,clock()]);
  }
 });
}
