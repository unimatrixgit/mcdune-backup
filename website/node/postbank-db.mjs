import {WAR_CAMPAIGN_SCHEMA} from './war-campaign-store.mjs';
import {ECONOMY_OPERATION_SCHEMA} from './economy-operations.mjs';
import {WAR_SETTLEMENT_JOB_SCHEMA} from './war-settlement-jobs.mjs';
import {WAR_MUSTER_SCHEMA} from './war-muster.mjs';
import {WAR_EXCHANGE_SCHEMA} from './war-exchange.mjs';
import {EXCHANGE_INCENTIVE_SCHEMA} from './exchange-incentive.mjs';
import {GUILD_SUBSIDY_SCHEMA} from './guild-subsidy.mjs';
import {GUILD_ROUTE_SCHEMA} from './guild-route-bindings.mjs';
import {GUILD_SCHEMA,SMUGGLER_PASSAGE_SCHEMA,TRAVEL_LADDER_SCHEMA,TRAVEL_BOUNTY_SCHEMA,TRAVEL_BOUNTY_CLAIM_SCHEMA,TRAVEL_OPEN_PASSAGE_SCHEMA} from './game-guild.mjs';
import {HOME_SCHEMA} from './game-home.mjs';
import {DEED_PURCHASE_SCHEMA} from './deed-purchases.mjs';
import {ESTATE_SCHEMA} from './postbank-estates.mjs';
import {PROMOTION_DELIVERY_SCHEMA} from './jarvis-promotions.mjs';
import {POLITICAL_JOB_BANK_SCHEMA} from './political-jobs.mjs';
import {EVENT_SCHEMA} from './jarvis-events.mjs';
import {CAMPAIGN_SCHEMA} from './election-campaigns.mjs';
import {RIHLA_SCHEMA} from './rihla.mjs';
import {RIHLA_CASH_SCHEMA} from './rihla-cash.mjs';
import {NETWORTH_SCHEMA} from './personal-networth.mjs';
import {initializeJarvisListings} from './jarvis-listings.mjs';
import {JARVIS_CHARGE_SCHEMA} from './jarvis-payments.mjs';
import {CLAIM_RESET_SCHEMA} from './claim-test-reset.mjs';
import {CLAIM_PRODUCT_SCHEMA} from './postbank-claim-products.mjs';
import mysql from 'mysql2/promise';
import {readFile} from 'node:fs/promises';
export async function openPostbankDatabase(settings){
 if(settings.POSTBANK_DB_CONFIG){const raw=JSON.parse(await readFile(settings.POSTBANK_DB_CONFIG,'utf8'));settings={...settings,BANK_DB_NAME:raw.database,BANK_DB_USER:raw.user,BANK_DB_PASSWORD:raw.password,BANK_DB_HOST:raw.host,BANK_DB_PORT:raw.port};}
 const name=settings.BANK_DB_NAME;
 if(!name)return null;
 if(!/^[a-z][a-z0-9_]{2,63}$/.test(name)||name===settings.DB_NAME||!settings.BANK_DB_USER||!settings.BANK_DB_PASSWORD)throw Error('A separate Postbank database and credentials are required.');
 const pool=mysql.createPool({host:settings.BANK_DB_HOST||'127.0.0.1',port:Number(settings.BANK_DB_PORT||3306),database:name,user:settings.BANK_DB_USER,password:settings.BANK_DB_PASSWORD,connectionLimit:4,supportBigNumbers:true,bigNumberStrings:true,charset:'utf8mb4',connectTimeout:8000});
 const api=c=>({async query(sql,args=[]){return(await c.execute(sql,args))[0];},async first(sql,args=[]){return(await c.execute(sql,args))[0][0]||null;}});
 const db={async query(sql,args=[]){return(await pool.execute(sql,args))[0];},async first(sql,args=[]){return(await pool.execute(sql,args))[0][0]||null;},async transaction(work){const c=await pool.getConnection();try{await c.beginTransaction();const result=await work(api(c));await c.commit();return result;}catch(error){await c.rollback();throw error;}finally{c.release();}},async close(){await pool.end();}};
 try{for(const sql of(await readFile(new URL('./postbank-schema.sql',import.meta.url),'utf8')).split(';').map(s=>s.trim()).filter(Boolean))await db.query(sql);for(const sql of [...CLAIM_PRODUCT_SCHEMA,CLAIM_RESET_SCHEMA])await db.query(sql+' ENGINE=InnoDB DEFAULT CHARSET=utf8mb4');await db.query(NETWORTH_SCHEMA);for(const sql of [...RIHLA_SCHEMA,...RIHLA_CASH_SCHEMA,...EVENT_SCHEMA,...WAR_EXCHANGE_SCHEMA,...WAR_MUSTER_SCHEMA,WAR_CAMPAIGN_SCHEMA,WAR_SETTLEMENT_JOB_SCHEMA,...CAMPAIGN_SCHEMA])await db.query(sql);await initializeJarvisListings(db);await db.query(DEED_PURCHASE_SCHEMA);await db.query(ESTATE_SCHEMA+' ENGINE=InnoDB DEFAULT CHARSET=utf8mb4');await db.query(PROMOTION_DELIVERY_SCHEMA);for(const sql of POLITICAL_JOB_BANK_SCHEMA)await db.query(sql);await db.query(JARVIS_CHARGE_SCHEMA);await db.query(GUILD_SCHEMA);for(const sql of [...GUILD_SUBSIDY_SCHEMA,...EXCHANGE_INCENTIVE_SCHEMA])await db.query(sql);await db.query(SMUGGLER_PASSAGE_SCHEMA);await db.query(TRAVEL_LADDER_SCHEMA);await db.query(TRAVEL_BOUNTY_SCHEMA);await db.query(TRAVEL_BOUNTY_CLAIM_SCHEMA);await db.query(TRAVEL_OPEN_PASSAGE_SCHEMA);await db.query(GUILD_ROUTE_SCHEMA);db.guildRouteBindingsEnabled=true;await db.query(HOME_SCHEMA);await ensureClaimBatchColumns(db);await ensureCreditColumns(db);await ensurePostbankIndexes(db);await db.query(ECONOMY_OPERATION_SCHEMA);}catch(error){await pool.end();throw error;}
 return db;
}

// Apply only missing indexes to this independent bank database. Concurrent worker
// startup can race CREATE INDEX; a duplicate-name result is safe to ignore.
export const POSTBANK_INDEXES=[['pb_statement_archives','pb_statement_worker_due','state,retry_at,lease_until,month,account_id'],['pb_orders','pb_orders_source_period','source_id,created_at,id'],['pb_orders','pb_orders_target_period','target_id,created_at,id'],['pb_orders','pb_orders_queue_period','state,mode,created_at,id'],['pb_entries','pb_entries_account_period','account_id,created_at,id'],['pb_credit_loans','pb_credit_client_state','client_number,state,created_at'],['pb_credit_loans','pb_credit_payout_due','state,queued_at,id'],['pb_credit_loans','pb_credit_repayment_due','state,next_due_at,id'],['pb_credit_actions','pb_credit_action_due','state,created_at,id'],['pb_credit_events','pb_credit_contract_history','loan_id,created_at']];
export async function ensurePostbankIndexes(db){
 for(const [table,name,columns]of POSTBANK_INDEXES){const found=await db.first('SELECT INDEX_NAME FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME=? AND INDEX_NAME=? LIMIT 1',[table,name]);if(found)continue;try{await db.query(`CREATE INDEX ${name} ON ${table} (${columns})`);}catch(error){if(error.code!=='ER_DUP_KEYNAME'&&error.errno!==1061)throw error;}}
}

// Additive migration for banks that already installed the read-only credit preview.
export const CREDIT_COLUMNS={first_instalment_minor:'BIGINT NOT NULL DEFAULT 0',accepted_by:'CHAR(36) NULL',queued_at:'BIGINT NULL',offer_expires_at:'BIGINT NULL',borrower_hold_minor:'BIGINT NOT NULL DEFAULT 0'};
export const INSTALMENT_COLUMNS={accrual_at:'BIGINT NULL',accrual_remaining_minor:'BIGINT NULL',accrued_interest_minor:'BIGINT NOT NULL DEFAULT 0'};
export async function ensureCreditColumns(db){
 for(const [table,columns] of [['pb_credit_loans',CREDIT_COLUMNS],['pb_credit_instalments',INSTALMENT_COLUMNS]])for(const [column,type] of Object.entries(columns)){
  const found=await db.first('SELECT COLUMN_NAME FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME=? AND COLUMN_NAME=?',[table,column]);if(found)continue;
  try{await db.query(`ALTER TABLE ${table} ADD COLUMN ${column} ${type}`);}catch(error){if(error.code!=='ER_DUP_FIELDNAME'&&error.errno!==1060)throw error;}
 }
}

export async function ensureClaimBatchColumns(db){const found=await db.first("SELECT COLUMN_NAME FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='pb_claim_batches' AND COLUMN_NAME='payer_entity_id'");if(!found)try{await db.query('ALTER TABLE pb_claim_batches ADD COLUMN payer_entity_id CHAR(36) NULL');}catch(error){if(error.errno!==1060&&error.code!=='ER_DUP_FIELDNAME')throw error;}}
