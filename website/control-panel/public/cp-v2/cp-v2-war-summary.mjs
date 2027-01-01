// Adapted from Tomut0/SimpleClansStats CountWidget.svelte (Apache-2.0).
// Copyright 2021-2024 Minat0_. See vendor/simpleclansstats/LICENSE.txt.
// Modified for the existing DuneRealms DOM shell and verified JARVIS quest data.
import {element as el} from './cp-v2-page-template.mjs';

export function warCounter(title,value,{format='number'}={}){
 const display=format==='compact'?value.toLocaleString(undefined,{notation:'compact',maximumFractionDigits:1}):format==='plain'?Math.trunc(value).toString():value.toLocaleString();
 const card=el('section',undefined,'war-counter');
 card.append(el('h4',title),el('strong',display));
 return card;
}

export function warSummary(quests,{now=Date.now()}={}){
 const current=q=>Number(q.expiresAt)>now;
 const panel=el('section',undefined,'war-summary');
 panel.setAttribute('aria-label','Your clan campaign overview');
 const values=[
  ['Open campaigns',quests.filter(q=>q.state==='issued'&&current(q)).length],
  ['Awaiting office decision',quests.filter(q=>q.state==='defeat-recorded').length],
  ['Victories',quests.filter(q=>q.state==='applied'&&q.receipt).length],
  ['Defeats',quests.filter(q=>q.state==='defeated'&&q.receipt?.outcome==='defender-victory').length]
 ];
 for(const [title,value]of values)panel.append(warCounter(title,value));
 return panel;
}
