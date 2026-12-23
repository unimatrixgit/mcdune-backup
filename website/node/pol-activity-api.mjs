import {createQuestActivityAPI} from './quest-activity-api.mjs';
export const createPOLActivityAPI=(db,keys,settings,options)=>createQuestActivityAPI(db,keys,settings,{...options,namespace:'pol'});
