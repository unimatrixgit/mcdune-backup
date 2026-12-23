// One catalogue for the public collection and the Postbank workspace.
export const NOTE_SERIES=[
 [5,'Chani','Aqua vita est'],[10,'Stilgar','Potentia ex deserto'],
 [20,'Gurney Halleck','Aromata fluant'],[50,'Duncan Idaho','Fidelis usque ad mortem'],
 [100,'Lady Jessica','Timor mentem necat'],[200,'Princess Irulan','Initium res delicata est'],
 [500,'Duke Leto Atreides','Honor ante omnia'],[1000,'Paul Atreides','Dormiens expergisci debet'],
 [5000,'Leto II','Via aurea']
];
export const COIN_SERIES=[
 ['001','0.01 DM','Red copper'],['002','0.02 DM','Dark bronze'],
 ['005','0.05 DM','Yellow brass'],['010','0.10 DM','Silver-grey nickel'],
 ['020','0.20 DM','Golden alloy'],['050','0.50 DM','Silver ring · brass centre'],
 ['1dm','1 DM','Circulation · dark nickel'],['2dm','2 DM','Copper ring · silver centre'],
 ['1dm-silver','1 DM · Silver','Order of the Crysknife · collector edition'],
 ['1dm-gold','1 DM · Gold','Order of the Crysknife · collector edition']
];
export function renderDunemarkCollection(){
 const assets='https://www.dunerealms.com/assets/currency/';
 const figure=(id,title,caption,file,kind)=>`<figure class="dm-piece dm-${kind}" id="${id}"><a href="${assets+file}" target="_blank" rel="noopener" aria-label="Open ${title} artwork"><img src="${assets+file}" alt="${title}: front and reverse" loading="lazy" decoding="async"></a><figcaption><h3>${title}</h3><p>${caption}</p><a href="${assets+file}" target="_blank" rel="noopener">View full artwork ↗</a></figcaption></figure>`;
 return `<section class="dm-collection" aria-label="The Dunemark collection"><p class="dm-introduction">The currency of the realms. An imperial family of Minecraft-inspired notes and distinctive metal coins, issued by the Federal Imperial Reserve.</p><nav class="dm-jump" aria-label="Collection sections"><a href="#dm-notes">Banknotes</a><a href="#dm-coins">Coins</a><a href="#dm-commemorative">Commemorative</a></nav><section id="dm-notes"><h2>Imperial banknotes</h2><p>One series, nine portraits. The 1,000 and 5,000 DM editions carry an additional golden border. Latin mottos hide small echoes of the Dune universe.</p><div class="dm-notes">${NOTE_SERIES.map(([value,name,motto])=>figure('dm-note-'+value,value.toLocaleString('en')+' DM · '+name,motto,'note-'+value+'-transparent-v1.png','note')).join('')}</div></section><section id="dm-coins"><h2>Coins of the realms</h2><p>Different finishes distinguish each denomination. The silver and gold 1 DM collector editions honour the Order of the Crysknife: <em>In honorem Ordinis Cultri Sacri.</em></p><div class="dm-coins">${COIN_SERIES.map(([id,label,finish])=>figure('dm-coin-'+id,label,finish,'coin-'+id+'.png','coin')).join('')}</div></section><section id="dm-commemorative"><h2>Commemorative editions · 0 DM</h2><p>Special zero-value editions in the Federal Imperial Reserve series.</p>${figure('dm-zero-leto','0 DM · In the search for Leto II','Quaerite et invenietis','note-0-leto-transparent-v1.png','note')}${figure('dm-zero-house','0 DM · House Unimatrix-Artreides','Ut vivat, crescat et floreat DuneRealms','note-0-house-transparent-v1.png','note')}</section><p class="dm-caption">Fictional game currency · No cash value. Artwork does not create a balance or replace the currency ledger.</p></section>`;
}
