// Fixed POL namespace of the shared verified activity adapter.
import {questActivitySchema,initializeQuestActivityEvents,createQuestActivityEvents,verifiedQuestActivities,currentActivityPlayer} from './quest-activity-events.mjs';
export const POL_ACTIVITY_SCHEMA=questActivitySchema('pol');
export const initializePOLActivityEvents=db=>initializeQuestActivityEvents(db,'pol');
export const createPOLActivityEvents=(db,keys,options)=>createQuestActivityEvents(db,keys,{...options,namespace:'pol'});
export const verifiedPOLActivities=(db,keys,options)=>verifiedQuestActivities(db,keys,{...options,namespace:'pol'});
export const currentPOLPlayer=currentActivityPlayer;
