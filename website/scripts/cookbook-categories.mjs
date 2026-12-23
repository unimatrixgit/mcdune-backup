export const categoryLabels = Object.freeze({
  baking: 'Bread & Baking',
  cheese: 'Cheese',
  christmas: 'Christmas',
  coffee: 'Coffee',
  crops: 'Crops & Seeds',
  desserts: 'Desserts & Chocolate',
  drinks: 'Juices & Other Drinks',
  ingredients: 'Ingredients & Prep',
  meals: 'Other Meals',
  meat: 'Meat',
  pasta: 'Pasta & Pizza',
  seafood: 'Seafood',
  soups: 'Soups & Stews',
  spice: 'Spice & Water',
  wine: 'Wine & Spirits',
  workshops: 'Workshops & Tools',
});

const alcoholKinds = new Set(['beer','wine','liqueur','vodka']);
const machines = new Set(['dough_maker','flour_mill','fermenter','cheese_ager','wine_aging_barrel','champenoise_barrel',
  'dunesponge','farmers_bucket','crafted_elytra','coffee_brewer']);
const pastaTypes = new Set(['spaghetti','penne','tagliatelle']);

export function cookbookCategory(recipe, product) {
  const id = recipe.output.id;
  let category;
  if (Object.hasOwn(categoryLabels, product?.category)) category=product.category;
  else if (['cheese','cheese_ager'].includes(id)||id.endsWith('_curd')||product?.inputs.some(input=>input.id===id+'_curd')) category='cheese';
  else if (machines.has(id)||id.startsWith('dunechest_')||id.startsWith('starter-')
    ||/^spice_(?:furnace|smoker|blast_furnace|campfire|soul_campfire|tender)$/.test(id)) category='workshops';
  else if (product?.station==='brew'||['coffee_beans','ground_coffee','roasted_coffee_beans','espresso_grounds'].includes(id)) category='coffee';
  else if (id==='ordos_cullen_skink'||product?.station==='fish'||/(?:lobster|shrimp|oyster|sandtrout|spice_trout|roggevleugel|caviar|fish|salmon|cod)/.test(id)) category='seafood';
  else if (product?.station==='crop'||id.endsWith('_seeds')) category='crops';
  else if (alcoholKinds.has(product?.kind)) category='wine';
  else if (product?.kind==='drink') category='drinks';
  else if (product?.kind==='soup'||/(?:^|_)(?:broth|soup|stew|stock)$/.test(id)) category='soups';
  else if (pastaTypes.has(id)||/(?:spaghetti|penne|tagliatelle|pasta|pizza)/.test(id)) category='pasta';
  else if (['ordos_scottish_shortbread','ordos_scottish_oatcakes','ordos_selkirk_bannock'].includes(id)) category='baking';
  else if (['ordos_cranachan','ordos_clootie_dumpling','ordos_scottish_tablet'].includes(id)) category='desserts';
  else if (/(?:cake|tart|praline|chocolate|cookie|biscuit|pudding|pastry|dessert)/.test(id)) category='desserts';
  else if (/(?:bread|baguette|croissant|flour|dough|bun|loaf)/.test(id)) category='baking';
  else if (!product&&/(?:spice|water_vial|water_of_life)/.test(id)) category='spice';
  else if (product?.kind==='resource'||recipe.acquisition&&!product?.nutrition) category='ingredients';
  else if (/(?:pork|beef|steak|poultry|rabbit|hoglin|jerboa|chukka|sausage|venison|bacon|ham|burger|sauerbraten|guanciale|salami|jerky)/.test(id)) category='meat';
  else category=product?'meals':'ingredients';
  return {...recipe,category,categoryLabel:categoryLabels[category]};
}
