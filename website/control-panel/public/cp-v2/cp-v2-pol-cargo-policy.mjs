// Fixed fictional Minecraft cargo, existing Guild passage and native inventory
// escrow. All quantities are explicit and the player must retain the sealed parcel.
export const POL_CARGO_TASKS=Object.freeze([
 {id:'POL-FREMEN-02',metric:'pol-spice-transport',item:'spice',quantity:12,label:'Raw Spice',fixedFaction:'fremen'},
 {id:'POL-GUILD-02',metric:'pol-verified-manifest',item:'spice',quantity:4,label:'Raw Spice'},
 {id:'POL-GUILD-03',metric:'pol-route-service',item:'refined_spice',quantity:2,label:'Refined Spice'}
].map(Object.freeze));
export const polCargoTask=id=>POL_CARGO_TASKS.find(t=>t.id===id)||null;
export const POL_CARGO_DESTINATIONS=Object.freeze({atreides:{server:'caladan',bank:'caladan',role:'thufir_hawat'},harkonnen:{server:'giedi-prime',bank:'giedi_prime',role:'piter_de_vries'},corrino:{server:'kaitain',bank:'kaitain',role:'hasimir_fenring'},ordos:{server:'sigma-draconis-iv',bank:'sigma_draconis_iv',role:'roma_atani'},fremen:{server:'arrakis',bank:'arrakis',role:'stilgar'}});
