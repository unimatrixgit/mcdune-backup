const rows=[
 ['SPICE','Sand and Spice','Harvest 2 raw spice on Arrakis with a Spice Harvest Shovel.','flight-spice',2,50,[]],
 ['REFINE','The Refiner','On Arrakis, open this quest beside an Arrakis Smuggler and give the refiner 2 raw spice to receive 2 refined spice.','flight-refined',2,75,['SPICE']],
 ['DEBRIS','Buried in Fire','Enter Harkonnen’s Nether and obtain 10 ancient debris. Eight scraps will become netherite; two are reserved for contaminated spice.','flight-debris',10,100,[]],
 ['SCRAP','Out of the Furnace','In Harkonnen’s Nether, smelt the 10 ancient debris into 10 netherite scraps and take them from the furnace.','flight-scrap',10,100,['DEBRIS']],
 ['GOLD','A Golden Binder','Obtain 8 gold ingots in Harkonnen’s Nether for the netherite alloy.','flight-gold',8,75,['SCRAP']],
 ['NETHERITE','Forge the Alloy','In Harkonnen’s Nether, craft 2 netherite ingots: each uses 4 scraps and 4 gold ingots. Keep the remaining 2 scraps.','flight-netherite',2,150,['GOLD']],
 ['CONTAMINATE','A Dangerous Catalyst','Return to an Arrakis Smuggler and open this quest. Turn in 2 refined spice and 2 netherite scraps for 2 contaminated spice.','flight-contaminated',2,100,['REFINE','SCRAP']],
 ['MEMBRANES','Night Hunter','Obtain 2 phantom membranes on Caladan. Hunt phantoms after several nights without sleep.','flight-membrane',2,75,[]],
 ['IRON','Imperial Iron','On Kaitain, smelt raw iron and take at least 2 iron ingots from a furnace or blast furnace.','flight-iron',2,50,[]],
 ['DIAMOND','Under the Ice','Obtain a diamond on Ordos.','flight-diamond',1,100,[]],
 ['CRAFT','Wings over the Desert','Return to Arrakis. Complete the preparation quests to reveal the elytra recipe. Craft the elytra there.','flight-crafted',1,250,['NETHERITE','CONTAMINATE','MEMBRANES','IRON','DIAMOND']],
 ['ACQUIRE','Another Way to Fly','Alternatively, buy and receive an elytra through the Exchange, or obtain an elytra from an End ship. This completes the elytra preparation and acquisition quests and grants their unclaimed rewards once. The armour merge still requires a real physical merge.','flight-elytra-acquired',1,0,[]]
];
rows.push(['MERGE','Wings and Armour','Merge one elytra with a chestplate at an anvil. Keep the chestplate’s existing protection, enchantments, durability, grade and Origin World; one elytra is consumed. No additional currency fee.','flight-merged',1,0,[]]);
export const ELYTRA_QUESTS=Object.freeze(rows.map(([suffix,title,objective,metric,target,xp,requires])=>Object.freeze({id:'POL-ELYTRA-'+suffix,title,objective,metric,target,xp,requires:requires.map(v=>'POL-ELYTRA-'+v),requiresAny:[],branch:'elytra',season:'S01',revision:1,optional:true,verifiedOnly:true,xpType:'pol'})));
export const ELYTRA_BRANCH=Object.freeze({id:'elytra',office:null,title:'Wings across the Realms',issuer:'esmar_tuek',issuerName:'Esmar Tuek',theme:'Five worlds, two material chains, one elytra · Reputation XP',xpType:'pol',quests:ELYTRA_QUESTS,decisions:[]});
