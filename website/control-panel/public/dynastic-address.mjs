const first=(value,gender)=>{const parts=String(value||'').split(' / ');if(gender==='neutral')return ({'Lord / Lady':'House Leader','Duke / Duchess':'Ducal Ruler','Baron / Baroness':'Baronial Ruler','Prince / Princess':'Princely Ruler','Prince Imperial / Princess Imperial':'Imperial Ruler','Na-Baron / Na-Baroness':'Designated Heir'})[value]||parts[0].trim();return (gender==='female'?parts[1]||parts[0]:parts[0]).trim();};
// Display only. Auth, ownership and permission checks never consume this text.
export function dynasticAddress(person,clan,titles,role='ruler'){
 if(!person)return 'Not appointed';
 const name=String(person.characterName||person.displayName||person.username||'').replace(/_+/g,' ').replace(/\s+/g,' ').trim();
 if(!name)return 'Not appointed';
 const politics=['arms','envoy'].includes(role)?null:person.politicalIdentity;
 const emperor=politics?.poldeeds?.status==='available'&&politics.poldeeds.records.some(r=>r.office==='emperor');
 const raw=role==='ruler'?titles?.owner:role==='heir'?titles?.heir:role==='arms'?titles?.arms:role==='envoy'?titles?.envoy:titles?.consort;
 const title=emperor?(person.characterGender==='female'?'Padishah Empress':person.characterGender==='neutral'?'Padishah Sovereign':'Padishah Emperor'):first(raw,person.characterGender)||({ruler:'Ruler',heir:'Heir',consort:'Consort',arms:'Master-at-Arms',envoy:'Imperial Envoy'})[role];
 const house=String(clan?.name||'').trim().replace(/^House\s+/i,'');
 const recognition=politics?.register?.status==='available'&&politics.register.recognitions.some(h=>h.title==='Ter Electus'&&(!emperor||h.office==='emperor'));
 return title+' '+name+(house?' of '+house:'')+(recognition?' · Ter Electus':'');
}
