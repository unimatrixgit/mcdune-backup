import test from 'node:test';
import assert from 'node:assert/strict';
import {MAIN_MENU,canonicalMenuHref} from '../scripts/main-menu.mjs';

test('central Kits link retains its distinct canonical destination so menu reconciliation can reuse it',()=>{
 const kits='https://www.dunerealms.com/exchange.html?type=kits';
 const exchange=MAIN_MENU.find(([name])=>name==='Trade')[1];
 assert.equal(canonicalMenuHref(kits),kits);
 assert.equal(canonicalMenuHref(exchange),exchange);
 assert.notEqual(canonicalMenuHref(kits),canonicalMenuHref(exchange));
 for(const type of ['kits-clan','kits-office','kits-player','kits-legendary'])assert.equal(canonicalMenuHref('https://www.dunerealms.com/exchange.html?type='+type),kits);
 assert.equal(canonicalMenuHref('https://www.dunerealms.com/exchange.html?type=recruitment&utm_source=test'),exchange);
});
