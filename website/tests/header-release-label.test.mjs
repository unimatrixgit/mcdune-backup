import test from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {applyReleaseLabels,RELEASE_LABEL} from '../scripts/release-branding.mjs';
import {sharedHomepageHeaderScript} from '../scripts/homepage-header.mjs';
test('homepage release text is built from the same manifest as the shared header',()=>{
 const html=readFileSync(new URL('../web/index.html',import.meta.url),'utf8');
 const built=applyReleaseLabels(html);
 assert.match(built, new RegExp('data-release-label>'+RELEASE_LABEL.replaceAll('.','\\.')+'<'));
 assert(!built.includes('1.2.0.1'));
 assert(built.includes('dunerealms-season-logo-beta.png'));
 assert(sharedHomepageHeaderScript().includes("label.textContent=releaseBadge.textContent"));
 assert.equal(applyReleaseLabels('<span>Personal text</span>'),'<span>Personal text</span>');
});
