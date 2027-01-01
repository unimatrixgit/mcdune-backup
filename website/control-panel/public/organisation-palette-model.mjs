const palettes={kaladam:['#173E68','#E8D8AA','#C7A253'],giedermark:['#7D2029','#D8C9AC','#B99A56'],kaiterhof:['#553568','#E7D9B7','#D2AD56'],sigmadraken_iv:['#24533A','#DDD3A6','#B69B55'],arrakduin:['#86643A','#E5C99A','#C9A85D'],veiled_concord:['#473454','#D6C7A4','#B49A57'],spacing_guild:['#173E4B','#D4D0AA','#C1A35C']};
export function paletteDefaults(home){const [primary,secondary,trim]=palettes[home]||palettes.kaladam;return {primary,secondary,trim};}
export function normalisePalette(value,home){
 if(value===undefined||value===null)return paletteDefaults(home);
 if(typeof value!=='object'||Array.isArray(value)||Object.keys(value).length!==3||!['primary','secondary','trim'].every(k=>typeof value[k]==='string'&&/^#[A-F0-9]{6}$/i.test(value[k])))throw new TypeError('Choose three valid six-digit house colours.');
 return Object.fromEntries(['primary','secondary','trim'].map(k=>[k,value[k].toUpperCase()]));
}
