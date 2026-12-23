import test from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {withCanonicalMenu,CANONICAL_MENU_SCRIPT,MAIN_MENU,ALL_MENU_LINKS} from '../scripts/main-menu.mjs';
import {withMenuBadges} from '../scripts/menu-updates.mjs';
test('publication leaves exactly one menu controller, including old unmarked assets',()=>{
 const unmarked=CANONICAL_MENU_SCRIPT.replace(/\/\*[^]*?\*\//g,'');
 const source=readFileSync(new URL('../web/portal-navigation.js',import.meta.url),'utf8');
 for(const input of [source,source+unmarked,unmarked+CANONICAL_MENU_SCRIPT]){
  const output=withCanonicalMenu(withMenuBadges(input));
  assert.equal(output.match(/const MAIN_MENU=/g)?.length,1);
  assert.equal(output.match(/new MutationObserver\(mark\)/g)?.length,1);
  assert.equal(withCanonicalMenu(output),output);
 }
 assert.ok(ALL_MENU_LINKS.some(([,href])=>href==='https://shop.dunerealms.com/'));
 assert.ok(MAIN_MENU.some(([name])=>name==='The realm'));
});

test('header account destinations remain visible without a separate session request',()=>{assert(!CANONICAL_MENU_SCRIPT.includes('/api/auth/session'));assert(CANONICAL_MENU_SCRIPT.includes('let authenticated=true'));});
