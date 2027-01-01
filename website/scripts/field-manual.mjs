import {QUEST_DEFINITIONS as quests} from '../node/progression-definitions.mjs';
import {RELEASE_VERSION} from './release-branding.mjs';

const escape = s => s.replaceAll('&','&amp;').replaceAll('<','&lt;').replaceAll('>','&gt;');
const journal = '<a href="https://clans.dunerealms.com/#quests/quests">Open my quest journal</a>';
const book = '<a href="https://www.dunerealms.com/imperial-recipe-book.html">Imperial Recipe Book</a>';
const groups = {a:'First steps',b:'Money and banking',c:'Spice harvesting',d:'Exploration and survival',e:'Jobs and wages',f:'Community',g:'Politics',h:'Equipment',i:'Kit sales',acquisitions:'Acquisitions'};
const chapter = (id,title,body,category='START HERE') => ({id,title,category,body,search:body.replace(/<[^>]+>/g,' ').replace(/\s+/g,' ').trim()});
const names = new Map(quests.map(q=>[q.id,q.title]));

export function fieldManual(existing) {
 const guide = [
 chapter('introduction','Introduction',`<p><strong>Open Beta ${RELEASE_VERSION}</strong> · Join <code>play.dunerealms.com</code> on Java (25565) or Bedrock (19132).</p>
 <p>You start in the Spacing Guild lobby. Your House determines where you go first. Choose a home, meet your adviser and take your first passage. Once you arrive, you can build a farm, trade with other players or prepare for Arrakis.</p>
 <h3>Where should I start?</h3><ul><li><a href="#your-first-session">Choose a House and leave the lobby</a></li><li><a href="#quests">Finish the prologue and track quests</a></li><li><a href="#industry">Build a powered workshop</a></li><li><a href="#new-terrain">Find Mooshroom trees and hot springs</a></li><li><a href="#spice-guide">Harvest your first spice</a></li></ul>
 <p>Looking for a recipe? Open the ${book}, select your production world and search for the result you want.</p>`),
 chapter('your-first-session','Your first session',`<ol><li>Accept the server resource pack and wait for the custom icons to load.</li>
 <li>Finish account setup and link the Minecraft account you’re playing on. Set a display name and write a bio of at least 10 characters.</li>
 <li>Choose your House. Atreides starts on Caladan, Harkonnen on Giedi Prime, Corrino on Kaitain, Ordos on Sigma Draconis IV and Fremen on Arrakis.</li>
 <li>Find your House Mentat in the Guild lobby, acknowledge the introduction and collect your starter kit.</li>
 <li>Check <a href="#quests">both prologue objectives</a> before asking the Guild Navigator for passage. Check access and fare before you travel.</li></ol>`),
 chapter('quests','Quests and the House Prologue',`<p>${journal} to check your active objectives, progress and current rewards. The following chapters list the Season 1 objectives by topic.</p>
 <h3>Stuck in the lobby?</h3><ol><li><strong>Meet your House Mentat.</strong> Speak to the adviser for your chosen House and acknowledge the introduction. Talking to the Navigator handles travel.</li>
 <li><strong>Ready for your first passage.</strong> Check the original account setup, linked character, display name, bio and starter kit. If you already passed the introduction, check the remaining requirements before repeating it.</li></ol>
 <h3>Why didn’t my counter change?</h3><p>Check the preceding quest first. For spice, harvest the deposit yourself. Buying spice gives no harvest credit. For earnings, a settled sale counts even if you spend the money later. Moving money between your own accounts gives no credit.</p>
 <p>Choose a track below. Each entry lists the objective and any previous quest you need.</p><ul>${Object.entries(groups).map(([id,title])=>`<li><a href="#quests-${id}">${title}</a></li>`).join('')}</ul>`),
 ...Object.entries(groups).map(([id,title])=>chapter('quests-'+id,title,`<p>${journal} · <a href="#quests">All tracks</a></p>`+
 quests.filter(q=>q.branch===id).map(q=>`<h3>${escape(q.title)}${q.optional?' (optional)':''}</h3><p>${escape(q.objective)}</p>${q.requires.length?'<p>Complete first — '+q.requires.map(key=>escape(names.get(key))).join(', ')+'</p>':''}`).join(''),'SEASON 1 QUESTS')),
 chapter('industry','Power and machine upgrades',`<p>Start with a generator, copper cable and a Machine Connector touching your electric machine. A lithium battery stores spare power. If the machine stalls, check fuel, the connector, the recipe and free output space.</p>
 <h3>Install an Industrial Overclocker</h3><p>Craft a Machine Block with iron blocks in the corners, copper blocks along the edges and a netherite ingot in the centre. Use that block in the centre of the upgrade, with diamonds in the corners, blue ice above and below, and redstone blocks on either side.</p>
 <p>Sneak and right-click a Macerator, Electric Furnace or Electric Blast Furnace with the upgrade. One module halves processing ticks, rounded up. Extra modules do not stack. A composter instead gains extra fill on successful inputs.</p><p>${book}</p>`,'FIELD NOTES'),
 chapter('new-terrain','Mooshroom trees and hot springs',`<p>Explore newly generated Mushroom Fields on Kaitain or Sigma Draconis IV. Shear Mooshroom leaves to collect them or break them normally for a chance at a sapling.</p>
 <h3>Grow a tall tree</h3><p>Plant four matching saplings in a 2 × 2 square. Allow room for 20–28 blocks of height. For automatic replanting, sneak and right-click the Chopblock with a sapling and stock its seed chest with at least four.</p>
 <h3>Recognise a hot spring</h3><p>Look for white calcite and dark basalt around bubbling water on Giedi Prime and Sigma Draconis IV. Watch for lava among the sulfur deposits. On Sigma, look out for sulfur cubes as well.</p>`,'FIELD NOTES'),
 chapter('spice-guide','Finding spice on Arrakis',`<p>Take water and a Spice Harvest Shovel. Search the desert near sietches, especially around 64–96 blocks from the centre. Fields are rare and can also appear farther out.</p><p>Use the special shovel on suspicious sand. Pressed spice blocks are a separate resource. For harvesting quests, collect raw spice yourself and check your journal before selling it.</p><p><a href="#sun-exposure-and-shelter">Plan your shelter</a> · <a href="#quests-c">Spice quests</a></p>`,'FIELD NOTES')
 ];
 for (const [id,name,house,tip] of [
  ['caladan','Caladan','Atreides','Start with a coastal farm. Check the Caladan filter in the recipe book before planting crops for a particular meal.'],
  ['giedi-prime','Giedi Prime','Harkonnen','Look for truffles to plant like potatoes. Explore the basalt and calcite around hot springs carefully.'],
  ['kaitain','Kaitain','Corrino','Search newly generated Mushroom Fields for Mooshroom saplings. Corrino also has access to Salusa Secundus.'],
  ['sigma-draconis-iv','Sigma Draconis IV','Ordos','Try Scottish turnips and venison recipes. Look for Mooshroom trees and watch for sulfur cubes near hot springs.'],
  ['arrakis','Arrakis','Fremen','Grow desert salad and drought-resistant wheat. Carry water when you leave shelter to search for spice.']
 ]) guide.push(chapter(id,name,'<p>Home of the '+house+'. '+tip+'</p><p>'+book+' · <a href="#new-terrain">Trees and hot springs</a> · <a href="#spice-guide">Spice guide</a></p>','HOMEWORLDS'));
 return [...guide,...existing.filter(old=>!guide.some(c=>c.id===old.id)).map(c=>c.id==='world-and-disclaimer'?c:{...c,category:'Archive · '+c.category.replace(/^Archive · /,'')})];
}
