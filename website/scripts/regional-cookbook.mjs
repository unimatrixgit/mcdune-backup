import {readFileSync} from 'node:fs';
import {cookbookCategory} from './cookbook-categories.mjs';

export const cookingWorlds = Object.freeze({sigma_draconis_iv:'Ordos / Sigma Draconis IV',kaitain:'Kaitain',caladan:'Caladan',arrakis:'Arrakis',giedi_prime:'Harkonnen / Giedi Prime',salusa_secundus:'Salusa Secundus'});
const catalogueUrl = new URL('../data/cookbook/regional-cooking.json',import.meta.url);
const stations={brew:'Coffee Brewer',fish:'Ocean fishing',craft:'Crafting table',smoker:'Smoker',harvest:'Harvest',milk:'Milking',forage:'Foraging',mill:'Macerator',fermenter:'Extractor',furnace:'Furnace',blast:'Blast Furnace',dough:'Dough Maker',crop:'Plant on farmland',ager:'Cheese Ager',ferment:'Extractor',wine_ager:'Wine Aging Barrel',sparkling_ager:'Champenoise Barrel'};
const sharedWorkshops=new Set(['redstone_timer','ixian_farm_dock','machine_wrench','landmark_torch','batbox','electric_furnace','electric_blast_furnace','electric_smoker','chopblock','windtrap','solar_panel','power_transformer','insulated_cable','dehumidifier','ice_maker','quarry','fusion_reactor','cold_fusion_reactor','uranium_rod','fusion_rod','fluid_pump','battery_box','voidring_ender_chest','voidring','industrial_incinerator']);

export function regionalCookbook(legacy, data=JSON.parse(readFileSync(catalogueUrl,'utf8'))) {
 if(data.schema!==1||data.policy!=='s1-item-metadata-v1'||!Array.isArray(data.items))throw Error('Unsupported regional cooking catalogue');
 const byId=new Map(),outputs=new Map(legacy.map(r=>[r.output.id,r.output]));
 const machineItems=new Map((data.machineRecipes??[]).map(row=>[row.id,row]));
 for(const row of data.items){
  if(!/^[a-z][a-z0-9_]*$/.test(row.id)||byId.has(row.id)||outputs.has(row.id))throw Error('Duplicate or invalid regional item '+row.id);
  if(!cookingWorlds[row.world]||!stations[row.station]||!Number.isInteger(row.mark)||row.mark<3||row.mark>14)throw Error('Invalid regional production '+row.id);
  if(row.quality!==['common','uncommon','rare','very_rare','legendary'][Math.floor(row.mark/3)]||!Array.isArray(row.lore)||!row.lore.length||row.lore.some(l=>typeof l!=='string'||!l.trim()))throw Error('Invalid authored metadata '+row.id);
  if(row.alcohol&&(row.alcohol.strength!==({beer:1,wine:2,liqueur:3,vodka:4})[row.kind]||row.alcohol.chance!==[0,.1,.2,.25,.35][row.alcohol.strength]||row.alcohol.nauseaSeconds>45||row.hydration<1||row.hydration>22))throw Error('Invalid alcohol '+row.id);
  byId.set(row.id,row);
 }
 function item(id){
  if(id==='tin_ore')return {id,name:'Deepslate Tin Ore',material:'infested_deepslate',custom:true,icon:'/recipe-icons/tin_ore.png',summary:'Mine tin with Silk Touch to keep the ore intact.'};
  if(id==='pale_oak_log_pallet')return {id,name:'Pale Oak Log Pallet',material:'barrel',custom:true};
  if(id.startsWith('minecraft:')){const material=id.slice(10);
   const hydration=data.thirst.rawFoodRestore?.[material];
   const stats=hydration?[{label:'Hydration restored',value:'+'+hydration+' points'}]:undefined;
   return {id:material,name:material==='potion'?'Plain water bottle':material.replaceAll('_',' ').replace(/\b\w/g,c=>c.toUpperCase()),material,custom:false,...(stats?{stats}:{})};}
  const row=byId.get(id);
  if(!row){const old=outputs.get(id);if(old)return old;const machine=machineItems.get(id);if(machine)return {id,name:machine.name,material:machine.material,custom:true,...(machine.icon?{icon:"/recipe-icons/"+machine.icon}:{})};if(id==='spice')return {id,name:'Genuine Melange Spice',material:'orange_dye',custom:true,icon:'/recipe-icons/spice.png'};if(id==='light_spice')return {id,name:'Genuine Salusa Light Spice',material:'yellow_dye',custom:true,icon:'/recipe-icons/light_spice.png'};if(id==='chukka_egg')return {id,name:'Chukka Egg',material:'egg',custom:true,icon:'/recipe-icons/chukka_egg.png'};if(id==='jerboa_raw_meat')return {id,name:'Raw Jerboa Meat',material:'rabbit',custom:true,icon:'/recipe-icons/jerboa_raw_meat.png'};throw Error('Unknown ingredient '+id);}
  const stats=[];
  const solidBonus=row.nutrition>0&&row.kind!=='drink'&&!row.alcohol?2:0;
  if(row.nutrition)stats.push({label:'Hunger restored',value:'+'+Math.min(20,row.nutrition+solidBonus)+' points'});
  if(row.saturation||solidBonus)stats.push({label:'Saturation per serving',value:'+'+Math.min(20,row.saturation+solidBonus)+' points'});
  if(row.hydration)stats.push({label:'Hydration restored',value:'+'+row.hydration+' points'});
  if(row.haste)stats.push({label:'Haste on all worlds',value:'Level '+row.haste.level+' for '+row.haste.seconds+' seconds'});
  if(row.alcohol)stats.push({label:'Drunkenness chance',value:Math.round(row.alcohol.chance*100)+'% per serving'});
  return {id:row.id,name:row.name,material:row.material,custom:true,quality:row.quality,equipmentMark:row.mark,lore:row.lore,stats,icon:'/recipe-icons/'+row.icon,summary:row.lore.join(' ')};
 }
 const workshopOutputs=new Set((data.additionalRecipes??[]).map(row=>row.output));
 const productionRows=data.items.filter(row=>!workshopOutputs.has(row.id)||!['ager','ferment'].includes(row.station));
 const machineForStation={brew:['coffee_brewer'],furnace:['electric_furnace'],blast:['electric_blast_furnace'],smoker:['electric_smoker']};
 const primary=productionRows.map(row=>{
  const presentationRole=row.kind==='resource'&&!['coffee_brewer','flour_mill','fermenter','cheese_ager','wine_aging_barrel','champenoise_barrel'].includes(row.id)?'ingredient':'product';
  const inputs=row.inputs.flatMap(ing=>{
   if(!Number.isInteger(ing.amount)||ing.amount<1||ing.amount>9)throw Error('Invalid ingredient quantity '+row.id);
   return Array.from({length:ing.amount},()=>row.world==='arrakis' && ing.id==='cabbage'
      ? {...item(ing.id),name:'Desert Salad',icon:'/recipe-icons/desert_salad.png'} : item(ing.id));
  });
  if(inputs.length>9||row.station==='smoker'&&inputs.length!==1)throw Error('Invalid native recipe '+row.id);
  if(row.station==='brew'&&(row.inputs.length!==2||row.inputs.some(input=>input.amount!==1)||inputs[0].material!=='potion'))throw Error('Invalid native coffee brew '+row.id);
  const productionWorlds=row.productionWorlds??(row.id==='sea_salt'?['caladan','kaitain']:[row.world]);
  if(!Array.isArray(productionWorlds)||!productionWorlds.length||new Set(productionWorlds).size!==productionWorlds.length||productionWorlds.some(key=>!cookingWorlds[key]))throw Error('Invalid production worlds '+row.id);
  const worldName=productionWorlds.map(key=>cookingWorlds[key]).join(' / ');
  const acquisition=row.id==='raw_lion_meat'?'Hunt an adult Desert Lion on Arrakis or collect meat from the Butcher Block. Supply the Animal Breeder with two Raw Jerboa Meat per pair. Tamed lions and cubs are protected from the butcher.':row.id==='scottish_turnip'?'Sow Scottish Turnip Seeds on Ordos farmland. Break mature plants to harvest turnips and seeds. The Ixian Farm Harvester accepts these seeds.':row.id==='kaitain_honey'?'Use an empty glass bottle on a full beehive or bee nest on Kaitain.':row.station==='crop'&&row.notes?row.notes:row.id==='sandtrout_meat'?'Dropped by genuine sandtrout on Arrakis.':row.station==='harvest'&&workshopOutputs.has(row.id)?undefined:row.station==='fish'?(row.world==='arrakis'?'Fish in the ponds at Sietch Tabr.':row.id==='ordos_wild_salmon'?'Reel in salmon from the cold waters of Ordos.':row.id==='reef_oysters'?'Catch while ocean fishing on Caladan, Kaitain, or Ordos.':row.id==='caladan_caviar'?'A bonus catch while fishing on Caladan.':row.id==='kaitain_caviar'?'An uncommon catch while ocean fishing on Kaitain.':'Catch while fishing on '+worldName+'.'):row.id==='coffee_beans'?'Plant genuine coffee beans on the side of cherry logs. Beans also drop from naturally decaying cherry leaves on both worlds.':row.id==='sea_salt'?'Mine a marked coastal salt deposit: each block drops 9 salt. Common in newly generated Caladan and Kaitain ocean seabeds; the old water-bucket recipe is removed.':row.id==='hazelnuts'?'Plant genuine hazelnuts on oak logs on Caladan. Pods grow like cocoa and ripe pods yield 3 hazelnuts. Natural oak and birch leaf decay also rarely yields hazelnuts.':{harvest:'Harvest the genuine animal in its native region; ordinary vanilla meat cannot replace the species-tagged ingredient.',milk:'Use a bucket on a real red or brown mooshroom on Kaitain.',forage:'Rarely gathered from naturally decaying oak or birch leaves on Caladan.',crop:'Plant genuine seeds on farmland. Eligible local structure chests and grass can supply seeds.'}[row.station];
  const cropNotes={
   milk_bottle:'A powered Milk Station can also fill empty glass bottles from nearby adult cows.',
   cabbage:'On Arrakis this grows as Desert Salad on dry farmland. Harvest by breaking the plant or using the Ixian farm harvester.',
   cabbage_seeds:'Find Desert Salad Seeds in Arrakis village chests. Plant on farmland without irrigation.',
   dates:'Gather dates from decaying oak leaves on Arrakis or find them in desert village chests.',
   desert_lavas:'Use regular wheat seeds on dry Arrakis farmland to grow wheat for flatbread.',
   white_grapes:'Plant on hydrated farmland. Pick ripe grapes by hand and leave the vine to regrow.',
   red_grapes:'Plant on hydrated farmland. Pick ripe grapes by hand and leave the vine to regrow.',
   tomato:'Plant on hydrated farmland with room for a second block.',
   witloof:'Sow on Caladan farmland. The Ixian Farm Harvester can replant it.',
   brussels_sprouts:'Sow on Caladan or Kaitain farmland. The Ixian Farm Harvester can replant it.',
   corrupted_wheat:'Sow IX Corrupted Wheat Seeds on dry farmland. An Ixian Farm Harvester can harvest and replant it.',
   venison_cuts:'Hunt the reindeer herds of the Ordos tundra on Sigma Draconis IV.',
  };
  const notes=[cropNotes[row.id]??acquisition,productionWorlds.includes('kaitain')&&row.inputs.some(i=>i.id==='minecraft:sugar')?'On Kaitain, a bottle of Kaitain Honey may replace one sugar.':'','Production: '+worldName+(row.id==='hoglin_cuts'?' Nether.':' overworld only.'),'Products can be carried, consumed and traded on every server.',inputs.some(i=>i.id==='potion')?'Use plain water; other potions are not accepted.':'',row.station==='brew'?'Add the second ingredient to the bottle in the Coffee Brewer. Use blaze powder or an adjacent powered Machine Connector.':'',(['rock_lobster','coastal_shrimp','reef_oysters'].includes(row.id))?'Caladan catches are Rare MK VI and restore 4 saturation when eaten.':'',row.alcohol?'Each successful serving has a '+Math.round(row.alcohol.chance*100)+'% chance of temporary drunkenness for '+row.alcohol.nauseaSeconds+' seconds.':''].filter(Boolean).join(' ');
  return {id:row.id,presentationRole,machineIds:machineForStation[row.station]??[],station:stations[row.station],inputs,output:item(row.id),amount:row.amount,shaped:false,world:row.world,productionWorlds,productionWorldLabels:Object.fromEntries(productionWorlds.map(key=>[key,cookingWorlds[key]])),worldName,collection:'Cooking & Baking Beta',acquisition:Boolean(acquisition),notes:notes+(row.id==='flour_mill'?' The Macerator uses a powered Machine Connector. Hay milling is only available on Caladan.':row.id==='fermenter'?' Use a powered Machine Connector. Insert one Guild pallet into the Extractor to recover its original contents, including all 64 pale oak logs. Leave the output slot free. Cheese production keeps its regional rules.':'')};
 });
 const extraIds=new Set(primary.map(row=>row.id));
 const extra=[...(data.additionalRecipes??[]),{id:'macerator_crush_pale_oak_pallet',name:'Pale Oak Resin',machine:'flour_mill',station:'mill',worlds:Object.keys(cookingWorlds),inputs:[{id:'pale_oak_log_pallet',amount:1}],output:'minecraft:resin_clump',amount:12,cookTicks:400,notes:'Pack 64 unstripped Pale Oak Logs at a Major Guild Freighter. Macerate one intact pallet with a powered Machine Connector.'}].map(row=>{
  if(extraIds.has(row.id)||(!byId.has(row.output)&&!row.output.startsWith('minecraft:'))||!Array.isArray(row.worlds)||!row.worlds.length||row.worlds.some(world=>!cookingWorlds[world])||!stations[row.station])throw Error('Invalid workshop recipe '+row.id);
  extraIds.add(row.id);
  const inputs=row.inputs.flatMap(input=>{if(!Number.isInteger(input.amount)||input.amount<1||input.amount>9)throw Error('Invalid workshop ingredient');return Array.from({length:input.amount},()=>item(input.id));});
  if(inputs.length>9||row.station!=='craft'&&(row.id==='macerator_crush_coarse_dirt'?row.inputs.length!==1||row.inputs[0].id!=='minecraft:coarse_dirt'||inputs.length!==4:row.id==='macerator_crush_tuff_obsidian'?row.inputs.length!==1||row.inputs[0].id!=='minecraft:tuff'||inputs.length!==4:inputs.length!==1)||!Number.isInteger(row.amount)||row.amount<1||row.amount>64)throw Error('Invalid workshop quantities');
  const worldName=row.worlds.map(key=>cookingWorlds[key]).join(' / ');
  const product=byId.get(row.output)??{};
  const primaryRoute=['ager','ferment'].includes(product.station);
  const notes=[row.id==='milk_bottles_to_bucket'?row.notes:'','Production: '+worldName+' overworld only.','Products can be carried, consumed and traded on every server.',row.worlds.includes('kaitain')&&row.inputs.some(i=>i.id==='minecraft:sugar')?'On Kaitain, a bottle of Kaitain Honey may replace one sugar.':'',
   row.machine?(row.notes?.replace('on BatBox power','with a powered Machine Connector')??('Place the ingredient in the '+stations[row.station]+'. Requires a powered Machine Connector.'))+' '+Math.ceil(row.cookTicks/(['macerator_crush_wheat_flour','macerator_crush_pale_oak_pallet','macerator_crush_clay'].includes(row.id)?10:4))/20+' seconds of active cooking.':row.id==='unpack_flour_sack'?'One sack returns six flour without loss.':'',
   row.id==='fermenter_cheese'?'Collect the empty milk bucket from the input slot.':'',
   product.alcohol?'Each successful serving has a '+Math.round(product.alcohol.chance*100)+'% chance of temporary drunkenness for '+product.alcohol.nauseaSeconds+' seconds.':''].filter(Boolean).join(' ');
  return {id:primaryRoute?row.output:row.id,machineIds:row.machine?[row.machine]:(machineForStation[row.station]??[]),station:stations[row.station],inputs,output:item(row.output),amount:row.amount,shaped:Boolean(row.shape),...(row.shape?{grid:Array.from({length:9},(_,i)=>row.shape[Math.floor(i/3)]?.[i%3]?inputs[0]:null)}:{}),world:row.worlds[0],productionWorlds:row.worlds,productionWorldLabels:Object.fromEntries(row.worlds.map(key=>[key,cookingWorlds[key]])),worldName,collection:'Cooking & Baking Beta',acquisition:false,notes};
 });
 const machines=(data.machineRecipes??[]).filter(row=>!row.inGameOnly).map(row=>{
  if(!Array.isArray(row.grid)||row.grid.length!==9||!row.worlds.length||row.worlds.some(world=>!cookingWorlds[world]))throw Error('Invalid machine grid '+row.id);
  const grid=row.grid.map(id=>id===null?null:item(id));
  const productionWorldLabels=Object.fromEntries(row.worlds.map(key=>[key,cookingWorlds[key]]));
  return {id:row.id,station:row.acquisition?stations.harvest:stations.craft,inputs:grid.filter(Boolean),grid,acquisition:Boolean(row.acquisition),
   output:{id:row.id,name:row.name,material:row.material,custom:true,summary:row.notes,
    ...(row.id==='redstone_timer'?{icon:'/recipe-icons/redstone_timer.png'}:row.icon?{icon:'/recipe-icons/'+row.icon}:{})},
   amount:row.amount??1,shaped:!row.shapeless,world:row.worlds[0],productionWorlds:row.worlds,productionWorldLabels,
   worldName:Object.values(productionWorldLabels).join(' / '),collection:row.seasonal?'Christmas':row.id.startsWith('ornithopter_')||row.id==='flight_power_cell'?'Aircraft':(row.model?.startsWith('dunerealms:mooshroom/')||['industrial_overclocker','industrial_machine_block','frequency_brush'].includes(row.id)||row.model?.startsWith('dunerealms:building/')||sharedWorkshops.has(row.id)||row.model?.startsWith('dunerealms:tekkit/')||['void_crystal','personal_shield','coarse_dirt'].includes(row.id))?'Workshops & Tools':'Spice Machines',
   category:row.seasonal?'christmas':'workshops',categoryLabel:row.seasonal?'Christmas':'Workshops & Tools',notes:row.notes};
 });
 return [...primary,...extra].map(recipe=>cookbookCategory(recipe,byId.get(recipe.output.id))).concat(machines);
}
