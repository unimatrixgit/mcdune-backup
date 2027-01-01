import {createQuestActivityAPI} from './quest-activity-api.mjs';
export const createPersonalActivityAPI=(db,keys,settings,options)=>createQuestActivityAPI(db,keys,settings,{...options,namespace:'personal'});
