import {questActivitySchema,initializeQuestActivityEvents,createQuestActivityEvents,verifiedQuestActivities} from './quest-activity-events.mjs';
export {PERSONAL_ACTIVITY_METRICS} from './quest-activity-events.mjs';
export const PERSONAL_ACTIVITY_SCHEMA=questActivitySchema('personal');
export const initializePersonalActivityEvents=db=>initializeQuestActivityEvents(db,'personal');
export const createPersonalActivityEvents=(db,keys,options)=>createQuestActivityEvents(db,keys,{...options,namespace:'personal'});
export const verifiedPersonalActivities=(db,keys,options)=>verifiedQuestActivities(db,keys,{...options,namespace:'personal'});
