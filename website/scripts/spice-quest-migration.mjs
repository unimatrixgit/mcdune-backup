import {openPostbankDatabase} from '../node/postbank-db.mjs';
import {ensureSpiceSaleStorage} from '../node/game-spice.mjs';
const bank=await openPostbankDatabase(process.env);
try{await ensureSpiceSaleStorage(bank);console.log('Spice receipt quest tracking ready; no balances changed.');}finally{await bank.close();}
