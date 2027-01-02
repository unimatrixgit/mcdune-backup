import {organisationMenuItems} from '../control-panel/public/cp-v2/cp-v2-organisation-navigation.mjs';
import {ALL_MENU_LINKS as MAIN_MENU} from '../scripts/main-menu.mjs';
const asset='https://www.dunerealms.com/assets/';
export const BADGE_SCOPES={
 corp:organisationMenuItems('company'),
 pol:organisationMenuItems('politics'),
 header:MAIN_MENU.map(([label,href,artwork])=>({label,href,artwork:asset+artwork})),
 cp:[['realm','My Realm','nav-account-v2.webp'],['bureau','Imperial Bureau','nav-staff-v2.webp'],['forge','DuneForge','nav-manual-v2.webp'],['post','Imperial Post','nav-support-v2.webp'],['bank','Imperial Postbank','imperial-postbank-v2.png'],['market','CHOAM Exchange','nav-exchange-v2.webp']].map(([id,label,artwork])=>({label,href:'https://cp.dunerealms.com/#'+id,artwork:asset+artwork})),
 clan:[['clan','My Clan','nav-clan-v2.webp'],['quests','Quests','nav-manual-v2.webp'],['kits','Clan Tailor','items/office_water.png'],['events','Events','nav-home-v2.webp']].map(([id,label,artwork])=>({label,href:'https://clans.dunerealms.com/#'+id,artwork:asset+artwork}))
};
