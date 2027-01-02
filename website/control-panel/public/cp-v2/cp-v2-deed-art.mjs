import {element as el} from './cp-v2-page-template.mjs';
export function createDeedArtwork(kind='clan') {
 const variants={clan:['organisation-deeds-clan-tiers-v1.png','Basic, Keyed and Royal clan deeds'],company:['organisation-deeds-company-tiers-v1.png','Basic, Keyed and Royal company deeds'],protected:['organisation-deeds-protected-v1.png','Veiled Concord and Spacing Guild protected institution charters'],keys:['organisation-deed-keys-v1.png','Silver and gold sealed charter keys']};
 const [file,description]=variants[kind]||variants.clan;
 const figure=el('figure',undefined,'organisation-deed-art'),image=el('img');
 image.src='https://cp.dunerealms.com/assets/'+file;image.alt=description;image.loading='lazy';image.decoding='async';
 figure.append(image,el('figcaption',description+' · Design reference; artwork does not confirm ownership or eligibility.'));
 return figure;
}
