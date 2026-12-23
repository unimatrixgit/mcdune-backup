// Central domain writes and Postbank entries must share one MySQL transaction.
// Never silently fall back to separate commits when databases are on different hosts.
export function atomicBankAccess(db,bank,{verifyStorage,centralTables=[],bankTables=[]}={}){
 if(bankTables.some(n=>!/^[a-z][a-z0-9_]{2,63}$/.test(n)))throw Error('Fixed bank table names required');
 let schema,storage;
 async function ready(){if(!storage)storage=(async()=>{
  if(!bank)throw Error('Banking unavailable');
  if(verifyStorage){schema=await verifyStorage();return;}
  const [b,c]=await Promise.all([bank.first('SELECT DATABASE() db,@@hostname host,@@port port,@@server_id server_id'),db.first('SELECT DATABASE() db,@@hostname host,@@port port,@@server_id server_id')]);
  if(!/^[a-z][a-z0-9_]{2,63}$/.test(b?.db||'')||!c||['host','port','server_id'].some(k=>String(b[k])!==String(c[k])))throw Error('One transactional bank server required');
  schema=b.db;await db.first('SELECT id FROM `'+schema+'`.pb_accounts LIMIT 1');
  for(const [database,tables]of [[schema,['pb_entities','pb_clients','pb_packages','pb_accounts','pb_account_authorisations','pb_orders','pb_entries','pb_audit',...bankTables]],[c.db,centralTables]]){
   if(!tables.length)continue;
   const rows=await db.query('SELECT TABLE_NAME name,ENGINE engine FROM information_schema.TABLES WHERE TABLE_SCHEMA=? AND TABLE_NAME IN ('+tables.map(()=>'?').join(',')+')',[database,...tables]);
   if(tables.some(n=>!rows.some(r=>r.name===n&&String(r.engine).toLowerCase()==='innodb')))throw Error('Transactional tables required');
  }
 })().catch(e=>{storage=null;throw e;});return storage;}
 function view(tx){const names=new Set(bankTables),qualify=sql=>schema?sql.replace(/\b[a-z][a-z0-9_]*\b/g,name=>name.startsWith('pb_')||names.has(name)?'`'+schema+'`.`'+name+'`':name):sql;return{query:(sql,args=[])=>tx.query(qualify(sql),args),first:(sql,args=[])=>tx.first(qualify(sql),args)};}
 return{ready,view};
}
