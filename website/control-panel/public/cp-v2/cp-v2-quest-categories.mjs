// Themed story-arc categories over the quest branches. Presentation only: quest ids, rewards,
// prerequisites and progress are never changed. Mirrors DuneRealmsGUI/src/main/resources/quest-categories.json.
import {LETO_CATEGORY} from './cp-v2-leto-quests.mjs';
export const QUEST_CATEGORIES=Object.freeze([
 {
  "id": "arrival",
  "title": "Arrival",
  "tagline": "First steps beneath a foreign sun.",
  "accent": "#d9b66a",
  "icon": "quests/arrival",
  "branches": [
   "a"
  ]
 },
 {
  "id": "coin",
  "title": "Coin of the Realm",
  "tagline": "Solari, ledgers and honest weights.",
  "accent": "#cfa24a",
  "icon": "quests/coin",
  "branches": [
   "b"
  ]
 },
 {
  "id": "melange",
  "title": "The Melange Path",
  "tagline": "From raw sand to refined spice.",
  "accent": "#e29a3f",
  "icon": "quests/melange",
  "branches": [
   "c",
   "spice-harvesting",
   "spice-upgrading"
  ]
 },
 {
  "id": "deep-desert",
  "title": "Deep Desert",
  "tagline": "Walk where the worms walk.",
  "accent": "#c98b54",
  "icon": "quests/deep-desert",
  "branches": [
   "d",
   "discoveries"
  ]
 },
 {
  "id": "place",
  "title": "A Place in the Realm",
  "tagline": "Earn a name, a trade and a seat at the table.",
  "accent": "#bfa77a",
  "icon": "quests/place",
  "branches": [
   "e",
   "f",
   "g"
  ]
 },
 {
  "id": "armoury",
  "title": "The Armoury",
  "tagline": "Stillsuits, steel and good design.",
  "accent": "#a89572",
  "icon": "quests/armoury",
  "branches": [
   "h",
   "i",
   "acquisitions"
  ]
 },
 {
  "id": "landsraad",
  "title": "The Landsraad Game",
  "tagline": "Four Houses. One game. No mercy.",
  "accent": "#b9863f",
  "icon": "quests/landsraad",
  "branches": [
   "atreides",
   "harkonnen",
   "corrino",
   "ordos"
  ]
 },
 {
  "id": "sons",
  "title": "Sons of the Sand",
  "tagline": "Water discipline, worm-sign and tribe.",
  "accent": "#d28b3c",
  "icon": "quests/sons",
  "branches": [
   "fremen",
   "fremen-husbandry"
  ]
 },
 {
  "id": "prophecy",
  "title": "The Prophecy",
  "tagline": "Faith, fear and the long game.",
  "accent": "#d8c79a",
  "icon": "quests/prophecy",
  "branches": [
   "faith-sisterhood",
   "faith-church",
   "bene"
  ]
 },
 {
  "id": "lanes",
  "title": "Lanes and Shadows",
  "tagline": "Guild lanes, smugglers' routes and hunted bounties.",
  "accent": "#b07a4a",
  "icon": "quests/lanes",
  "branches": [
   "guild",
   "smugglers",
   "bounty-jobs"
  ]
 },
 {
  "id": "contracts",
  "title": "Contracts of the Realm",
  "tagline": "Work for clan and company.",
  "accent": "#c3a060",
  "icon": "quests/contracts",
  "branches": [
   "clan",
   "company"
  ]
 },
 {
  "id": "wings",
  "title": "Wings across the Realms",
  "tagline": "Five worlds. One elytra.",
  "accent": "#e0c27c",
  "icon": "quests/wings",
  "branches": [
   "elytra"
  ]
 },
 {
  "id": "campaign",
  "title": "Campaign Banners",
  "tagline": "Banners raised, ground held.",
  "accent": "#b5653f",
  "icon": "quests/campaign",
  "branches": [
   "war-service"
  ]
 },
 LETO_CATEGORY
].map(c=>Object.freeze({...c,branches:Object.freeze([...c.branches])})));
export const OTHER_CATEGORY=Object.freeze({id:'other',title:'Other Work',tagline:'Quests outside the main story arcs.',accent:'#8f7a5a',icon:'quests/other',branches:Object.freeze([])});
const byBranch=new Map(QUEST_CATEGORIES.flatMap(c=>c.branches.map(b=>[b,c])));
const baseBranch=id=>typeof id==='string'?id.replace(/^(?:personal|pol):/,''):id;
export const categoryFor=branchId=>byBranch.get(baseBranch(branchId))||OTHER_CATEGORY;
export const STORY_LANES=Object.freeze({
 personal:'Personal Story Arcs',
 pol:'Reputation Story Arcs'
});
export function storyLanes(rows){
 if(!rows.some(row=>row.lane))return [{lane:null,title:'Story arcs',rows}];
 return Object.entries(STORY_LANES)
  .map(([lane,title])=>({lane,title,rows:rows.filter(row=>row.lane===lane)}))
  .filter(group=>group.rows.length);
}
export const bannerUrl=category=>new URL('./art/quests/'+category.id+'-banner.png',import.meta.url).href;
export const iconUrl=category=>new URL('./art/quests/'+category.id+'-icon.png',import.meta.url).href;
/** Branch rows [{id,title}] regrouped by category in catalogue order; unmapped branches land in "Other Work" last. */
export function groupBranches(rows){
 const groups=[];
 for(const category of [...QUEST_CATEGORIES,OTHER_CATEGORY]){
  const members=category===OTHER_CATEGORY?rows.filter(r=>categoryFor(r.id)===OTHER_CATEGORY):category.branches.map(id=>rows.find(r=>baseBranch(r.id)===id)).filter(Boolean);
  if(members.length)groups.push({category,rows:members});
 }
 return groups;
}
/** A themed arc can contain several legacy branches. Keep their IDs internal. */
export function groupJournalArcs(arcs){
 return groupBranches(arcs).map(({category,rows})=>{
  const quests=orderChapters(rows.flatMap(row=>row.quests));
  const done=quests.filter(quest=>quest.status==='done').length;
  return {category,quests,done,total:quests.length,ready:quests.filter(quest=>quest.status==='ready'&&quest.canClaim).length,complete:done===quests.length};
 });
}
/** Chapter order: prerequisites first, otherwise the server's own order. Stable and cycle-safe. */
export function orderChapters(rows){
 const byId=new Map(rows.map(r=>[r.id,r])),placed=new Set(),out=[];
 const place=(row,trail=new Set())=>{
  if(placed.has(row.id)||trail.has(row.id))return;trail.add(row.id);
  for(const parent of [...(row.requires||[]),...(row.requiresAny||[])]){const p=byId.get(parent);if(p)place(p,trail);}
  trail.delete(row.id);if(!placed.has(row.id)){placed.add(row.id);out.push(row);}
 };
 for(const row of rows)place(row);return out;
}
export function ensureStyles(){
 if(typeof document==='undefined'||document.querySelector('link[data-quest-categories]'))return;
 const css=document.createElement('link');css.rel='stylesheet';css.href=new URL('./cp-v2-quest-categories.css',import.meta.url).href;css.setAttribute?.('data-quest-categories','');document.head?.append(css);
}
/** Banner header for a category: sandy gradient art, title and tagline. */
export function categoryHero(category,el){
 ensureStyles();
 const hero=el('header',undefined,'quest-category-hero');hero.style.backgroundImage='url("'+bannerUrl(category)+'")';
 const text=el('div');text.append(el('h3',category.title),el('p',category.tagline));hero.append(text);return hero;
}
