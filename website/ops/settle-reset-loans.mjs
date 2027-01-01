import {openDatabase} from '../node/mysql.mjs';
import {openPostbankDatabase} from '../node/postbank-db.mjs';
import {openOrganisationKeyService} from '../node/organisation-key-service.mjs';
import {createEconomyRuntime,ECONOMY_EPOCH} from '../node/economy-runtime.mjs';
if(process.argv.length!==3||process.argv[2]!=='--authorised-repay-all='+ECONOMY_EPOCH)throw Error('The exact authorised loan settlement epoch is required');
const central=await openDatabase(process.env);let bank;
try{bank=await openPostbankDatabase(process.env);const keys=await openOrganisationKeyService(central,process.env);console.log(JSON.stringify(await createEconomyRuntime(central,bank,keys,{allowLoanSettlement:true}).repayLoans()));}
catch(e){console.error('Seasonal loan settlement not confirmed:',e.code||e.message);process.exitCode=1;}
finally{await Promise.allSettled([central.close(),bank?.close()]);}
