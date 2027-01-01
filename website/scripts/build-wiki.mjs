import {readFileSync,writeFileSync} from 'node:fs';
const web=new URL('../web/',import.meta.url);
const wiki=new URL('wiki.html',web);
const shell=readFileSync(wiki,'utf8');
const rows=[
  ['Arrakis','Our desert gameplay world; its generated terrain and survival rules are game design, not a reconstruction of the novel.'],
  ['Caladan','Our water-and-forest world profile.'],
  ['Giedi Prime','Our dark-stone world profile.'],
  ['Kaitain','Our plains world profile.'],
  ['Sigma Draconis IV','Our snowy world profile. Earlier project terminology also drew on Dune games; not every old label originated in the novels.'],
  ['House Atreides','The blue faction retains its existing movement and equipment rules.'],
  ['House Harkonnen','The red faction retains its existing combat rules.'],
  ['House Corrino','The purple faction retains its existing protection rules.'],
  ['House Ordos','The green faction retains its existing concealment rules. An additional gameplay faction; this table does not claim every source label originated in the novels.'],
  ['Fremen','Our desert faction; a player role rather than a portrayal of the books’ people.'],
  ['Spacing Guild / Navigators','Travel services and NPC roles in our game.'],
  ['CHOAM','Our trade and contract interface.'],
  ['Solaris','The displayed currency label; existing balances and accounting remain unchanged.'],
  ['Shai-Hulud','Our desert-creature label; the creature uses Minecraft entities and its own gameplay rules.'],
  ['Stillsuit / sietch','A water-saving suit and a desert settlement.'],
  ['Spice / melange','Spice is retained as our resource name. Its in-game effects are defined by the field manual, not by the novels.']
];
const esc=value=>String(value).replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const body=`<main id="main" class="adaptation-wiki"><p class="eyebrow">DUNEREALMS.COM / WORLD WIKI</p><h1>World guide</h1><p>DuneRealms is an unofficial fan project. The houses and planets draw on Dune and its games. Terrain, faction abilities and the economy follow our Minecraft server rules.</p><section id="dutch-inspired-names"><h2>Worlds, houses and equipment</h2><div class="table-scroll"><table><thead><tr><th scope="col">Name</th><th scope="col">Role in game</th></tr></thead><tbody>${rows.map(row=>'<tr>'+row.map(cell=>'<td>'+esc(cell)+'</td>').join('')+'</tr>').join('')}</tbody></table></div></section><section><h2>Our own supporting story</h2><p>Tavren Sile is a freight surveyor, Mira Vesk coordinates water deliveries, and Archivist Elian Voss preserves cargo records. Their dispute concerns a missing allocation and contradictory receipts. They are unrelated adults whose choices and evidence drive the story. This is an original supporting outline, not a claim that a playable questline has already shipped.</p></section><section><h2>Website names and existing server commands</h2><p>The public website labels have changed. Existing plugin filenames, world IDs, command arguments and saved data can still use older technical identifiers. Use commands exactly as shown in the field manual. A website rename does not rename a saved Minecraft world or change faction abilities. Older PDF downloads and plugin releases may also use earlier terminology.</p><p><a href="manual.html">Read the gameplay manual →</a></p></section><section><h2>Commemorative note artwork</h2><p>The Spacing Guild Reserve notes feature Minecraft-style fan interpretations of Stilgar, Aliah, Ghanima and Leto, alongside original character Mira Vesk. The 5,000-Solaris victory scene is imagined game artwork, not a book-accurate event. These character editions reintroduce source-work references; Dutch-inspired names, an original imperial seal and a disclaimer do not provide a licence for those characters or adaptations. The artwork is decorative game-currency art with no cash value and is not offered here as licensed merchandise.</p></section><section><h2>Sources and rights</h2><p>The <a href="https://dunenovels.com/dune/">official Dune book overview</a> describes the novel’s desert setting and spice premise. For the legal distinction between names and protected expression, see the <a href="https://www.copyright.gov/circs/circ33.pdf">U.S. Copyright Office guide to material not protected by copyright</a> and its <a href="https://www.copyright.gov/circs/circ14.pdf">guide to derivative works</a>. Names may separately raise <a href="https://www.uspto.gov/trademarks/search/likelihood-confusion">trademark confusion concerns</a>. These U.S. summaries are background, not a worldwide legal clearance.</p><p>This project remains unofficial. Original labels do not imply permission from any rights holder. Contact the operators about support or rights concerns at <span class="operator-contact"><button type="button" class="contact-reveal">Show contact email</button><noscript>Enable JavaScript to complete contact verification.</noscript></span>.</p></section></main>`;
if(!/<main\b[^>]*>[\s\S]*?<\/main>/.test(shell))throw Error('Missing wiki main');
writeFileSync(wiki,shell.replace(/<main\b[^>]*>[\s\S]*?<\/main>/,()=>body));
const manualFile=new URL('manual-data.json',web);
const chapters=JSON.parse(readFileSync(manualFile,'utf8')).filter(chapter=>chapter.id!=='world-and-disclaimer');
const chapterBody=body.replace(/^<main[^>]*>/,'').replace(/<\/main>$/,'').replace(/^<p class="eyebrow">.*?<\/p><h1>.*?<\/h1>/,'').replace('href="manual.html">Read the gameplay manual','href="#what-is-included">Continue to the gameplay manual');
chapters.unshift({id:'world-and-disclaimer',title:'Our world & disclaimer',category:'READ FIRST',body:chapterBody,search:chapterBody.replace(/<[^>]+>/g,' ')});
writeFileSync(manualFile,JSON.stringify(chapters)+'\n');
console.log('Built the standalone disclaimer and first manual chapter');
