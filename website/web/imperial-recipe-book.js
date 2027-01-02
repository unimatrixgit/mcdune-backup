import { itemLoreCard } from './item-lore-view.mjs';
const get = id => document.getElementById(id);
const node = (tag, text) => Object.assign(document.createElement(tag), { textContent: text });
const freight = get('guild-freight');
freight.addEventListener('toggle', async () => {
  if (!freight.open || freight.dataset.state) return;
  const count = get('freight-count');
  freight.dataset.state = 'loading';
  count.textContent = 'Loading freight…';
  try {
    const response = await fetch('/recipe-icons/guild-freight.json');
    if (!response.ok) throw Error('Freight unavailable');
    const {entries, columns, rows, atlas} = await response.json();
    const search = get('freight-search'), type = get('freight-type');
    const list = get('freight-list'), more = get('freight-more');
    const fold = text => text.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase();
    let matches, cursor;
    function page() {
      for (const {name, index, icon, style} of matches.slice(cursor, cursor + 24)) {
        const card = node('li', '');
        const image = node('span', '');
        const x = index % columns, y = Math.floor(index / columns);
        image.style.backgroundImage = 'url(' + (icon || atlas) + ')';
        image.style.backgroundSize = icon ? "contain" : columns * 100 + '% ' + rows * 100 + '%';
        image.style.backgroundPosition = icon ? "center" : x * 100 / (columns - 1) + '% ' + y * 100 / Math.max(1, rows - 1) + '%';
        if (icon) image.style.backgroundRepeat = 'no-repeat';
        card.append(image, node('strong', name + ' \u00d7 ' + (['masonry','timber'].includes(style) ? 64 : 16)));
        list.append(card);
      }
      cursor = list.childElementCount;
      more.hidden = cursor >= matches.length;
      count.textContent = cursor ? cursor + ' of ' + matches.length + ' designs' : 'No matching crates';
    }
    function filter() {
      const query = fold(search.value.trim());
      matches = entries.filter(row => (!type.value || row.style === type.value) && fold(row.name).includes(query));
      list.replaceChildren();
      cursor = 0;
      page();
    }
    more.addEventListener('click', page);
    search.addEventListener('input', filter);
    type.addEventListener('change', filter);
    filter();
    freight.dataset.state = 'ready';
  } catch {
    delete freight.dataset.state;
    count.textContent = 'Close and reopen the freight guide to retry.';
  }
});
if (location.hash === '#guild-freight') freight.open = true;
const worldFilter = get('recipe-world');
const categoryFilter = get('recipe-category');
const recipeUrl = (recipe, world) => {
  const params = new URLSearchParams();
  if (recipe) params.set('recipe', recipe.id);
  if (world) params.set('world', world);
  if (categoryFilter.value) params.set('category', categoryFilter.value);
  return '?' + params;
};
const link = (recipe, name = recipe.output.name) =>
  Object.assign(node('a', name), { href: recipeUrl(recipe, worldFilter.value) });

try {
  const response = await fetch('/recipe-catalogue.json');
  if (!response.ok) throw Error('Recipe catalogue unavailable');
  const recipes = await response.json();
  const items = new Map();
  for (const recipe of recipes) {
    if (!items.has(recipe.output.id)) items.set(recipe.output.id, recipe);
  }
  const worlds = new Map(recipes.flatMap(recipe => recipe.productionWorldLabels?Object.entries(recipe.productionWorldLabels):recipe.world&&recipe.worldName?[[recipe.world,recipe.worldName]]:[]));
  for (const [id, label] of [...worlds].sort((a, b) => a[1].localeCompare(b[1]))) {
    worldFilter.append(Object.assign(node('option', label), { value: id }));
  }
  const categories = new Map(recipes.filter(recipe => recipe.category && recipe.categoryLabel).map(recipe => [recipe.category, recipe.categoryLabel]));
  for (const [id,label] of [...categories].sort((a,b) => a[1].localeCompare(b[1]))) {
    categoryFilter.append(Object.assign(node('option',label),{value:id}));
  }
  const search = get('recipe-search');
  let selected;

  function matchingRecipes() {
    const world = worldFilter.value;
    const query = search.value.trim().toLowerCase();
    const category = categoryFilter.value;
    const results = new Map();
    for (const recipe of recipes) {
      if ((!world || (recipe.productionWorlds??[recipe.world]).includes(world)) && (!category || recipe.category===category) && recipe.output.name.toLowerCase().includes(query)
        && (category || query || recipe.presentationRole !== "ingredient")
        && !results.has(recipe.output.id)) results.set(recipe.output.id, recipe);
    }
    return [...results.values()].sort((a, b) => a.output.name.localeCompare(b.output.name));
  }

  function renderIndex() {
    const index = get('recipe-index');
    index.replaceChildren();
    let previous;
    for (const recipe of matchingRecipes()) {
      const letter = recipe.output.name[0].toUpperCase();
      if (previous !== letter) index.append(node('h2', letter));
      previous = letter;
      const anchor = link(recipe);
      if (recipe.output.id === selected?.output.id) anchor.setAttribute('aria-current', 'page');
      index.append(anchor);
      if (recipe.output.id === selected?.output.id && recipe.inputs.length) {
        const subgroup = node('ul');
        subgroup.className = 'recipe-subgroup';
        subgroup.setAttribute('aria-label', recipe.output.name + ' ingredients');
        for (const ingredient of new Map(recipe.inputs.map(item => [item.id,item])).values()) {
          const child = node('li');
          child.append(icon(ingredient), label(ingredient));
          subgroup.append(child);
        }
        index.append(subgroup);
      }
    }
    if (!index.childElementCount) index.append(node('p', 'No recipes match these filters.'));
  }

  function label(item) {
    const recipe = items.get(item.id);
    return recipe && item.id !== selected.output.id ? link(recipe, item.name) : node('span', item.name);
  }

  function icon(item) {
    const image = document.createElement('img');
    image.src = item.icon ?? '/assets/minecraft-items/' + item.material + '.png';
    image.alt = '';
    image.addEventListener('error', () => image.remove(), { once: true });
    return image;
  }

  function renderProduction() {
    const chain = get('recipe-production');
    chain.replaceChildren();
    const seen = new Set([selected.output.id]);
    function addIngredient(ingredient) {
      if (seen.has(ingredient.id)) return;
      seen.add(ingredient.id);
      const source = items.get(ingredient.id);
      if (source) for (const input of source.inputs) addIngredient(input);
      const step = node('li');
      const detail = node('div');
      detail.append(source ? link(source) : node('strong', ingredient.name));
      detail.append(node('p', source
        ? (source.acquisition ? 'Gather · ' : 'Make · ') + source.station + (source.worldName ? ' · ' + source.worldName : '')
        : 'Raw ingredient'));
      step.append(icon(ingredient), detail);
      chain.append(step);
    }
    for (const ingredient of selected.inputs) addIngredient(ingredient);
    const step = node('li');
    step.className = 'recipe-production-result';
    const detail = node('div');
    detail.append(node('strong', selected.output.name), node('p', (selected.acquisition ? 'Gather · ' : 'Finish · ') + selected.station));
    step.append(icon(selected.output), detail);
    chain.append(step);
  }

  function render(id) {
    selected = recipes.find(recipe => recipe.id === id) ?? matchingRecipes()[0];
    renderIndex();
    get('recipe').hidden = !selected;
    if (!selected) return;
    renderProduction();
    const ingredients = new Map();
    for (const item of selected.inputs) {
      const row = ingredients.get(item.id) ?? { item, count: 0 };
      row.count++;
      ingredients.set(item.id, row);
    }
    get('recipe-ingredients').replaceChildren(...[...ingredients.values()].map(({ item, count }) => {
      const row = node('li', '');
      const artwork = node('span', ''); artwork.className = 'ingredient-icon'; artwork.append(icon(item));
      const quantity = node('span', count + ' ×'); quantity.className = 'ingredient-quantity';
      row.append(quantity, label(item), artwork);
      return row;
    }));

    get('recipe-name').textContent = selected.output.name;
    const station = { 'Crafting table': 'crafting_table', Furnace: 'furnace', Smoker: 'smoker', 'Brewing stand': 'brewing_stand', 'Coffee Brewer': 'brewing_stand', 'Ocean fishing': 'fishing_rod', Harvest:'iron_sword', Milking:'bucket', Foraging:'oak_leaves', 'Flour Mill':'furnace', Fermenter:'furnace', 'Cheese Ager':'smoker', 'Wine Aging Barrel':'barrel', 'Champenoise Barrel':'barrel', 'Plant on farmland':'wheat_seeds' }[selected.station];
    get('recipe-station').replaceChildren(icon({ material: station }), node('span', (selected.acquisition?'Source: ':'Use a ') + selected.station.toLowerCase() + '.'+(selected.worldName?' Production: '+selected.worldName+'.':'')));
    get('recipe-result').replaceChildren(icon(selected.output));
    get('recipe-result').setAttribute('aria-label', selected.output.name);
    const card = itemLoreCard({ ...selected.output, nativeMetadata: true });
    if (selected.output.metadataMode === 'input') {
      card.querySelector('.item-lore-identity').replaceChildren(node('strong', 'Quality follows input'), node('em', 'MK follows input'));
    }
    if (selected.output.icon) card.querySelector('.item-lore-name img').src = selected.output.icon;
    get('recipe-item-summary').textContent = selected.output.summary;
    get('recipe-item-card').replaceChildren(card);
    get('recipe-output').textContent = (selected.possible ? 'Possible result' : 'Makes') + ' · ' + selected.amount + ' × ' + selected.output.name;
    const crafting = selected.station === 'Crafting table';
    const cooking = ['Furnace','Smoker','Flour Mill','Fermenter','Cheese Ager','Wine Aging Barrel','Champenoise Barrel'].includes(selected.station);
    get('recipe-station-layout').classList.toggle('recipe-station--crafting', crafting);
    get('recipe-station-layout').classList.toggle('recipe-station--cooking', cooking);
    const slots = crafting ? selected.grid ?? Array.from({ length: 9 }, (_, index) => selected.inputs[index]) : selected.inputs;
    get('recipe-grid').replaceChildren(...slots.map(item => {
      const slot = node('li', '');
      if (item) {
        slot.title = item.name;
        slot.setAttribute('aria-label', item.name);
        const source = items.get(item.id);
        if (source && item.id !== selected.output.id) {
          const anchor = link(source, '');
          anchor.setAttribute('aria-label', item.name); anchor.append(icon(item)); slot.append(anchor);
        } else slot.append(icon(item));
      }
      else slot.setAttribute('aria-label', 'Empty slot');
      return slot;
    }));

    if (cooking) {
      const heat = node('li', '');
      heat.className = 'recipe-heat';
      heat.setAttribute('aria-hidden', 'true');
      const fuel = node('li', '');
      fuel.title = 'Add any valid fuel';
      fuel.setAttribute('aria-label', 'Fuel slot');
      get('recipe-grid').append(heat, fuel);
    }

    const directions = crafting
      ? selected.shaped ? 'Arrange the ingredients exactly as shown.' : 'Place one ingredient in each occupied slot. The arrangement can vary.'
      : selected.acquisition ? 'Gather this ingredient from its authentic regional source.'
      : selected.station === 'Coffee Brewer' ? 'Place the base bottle below and the next ingredient above. Use blaze powder or an adjacent powered Machine Connector.'
      : selected.station === 'Brewing stand' ? 'Add the vial or potion below, place the spice above, and fuel the stand with blaze powder.'
      : 'Place the ingredient in the input slot and follow the station’s power requirements.';
    get('recipe-directions').textContent = [directions, selected.notes].filter(Boolean).join(' ');
    if (selected.id === 'boxing_machine') {
      const guide = Object.assign(node('a', 'Browse all packing recipes'), {href: '#guild-freight'});
      guide.addEventListener('click', () => { freight.open = true; });
      get('recipe-directions').append(' ', guide);
    }
    const machineUses = ['workshops', 'spice'].includes(selected.category)
      || recipes.some(entry => entry.machineIds?.includes(selected.output.id));
    const uses = machineUses ? recipes.filter(entry => entry.id !== selected.id
      && (entry.machineIds?.includes(selected.output.id) || entry.inputs.some(input => input.id === selected.output.id))
      && (!worldFilter.value || !entry.productionWorlds?.length || entry.productionWorlds.includes(worldFilter.value))) : [];
    get('recipe-machine-uses').hidden = !uses.length;
    get('recipe-machine-list').replaceChildren(...uses.map(entry => {
      const row = node('li');
      const inputs = new Map();
      for (const input of entry.inputs) inputs.set(input.name, (inputs.get(input.name) ?? 0) + 1);
      const ingredients = [...inputs].map(([name, count]) => count > 1 ? count + ' × ' + name : name);
      row.append(link(entry, entry.output.name + ' · ' + ingredients.join(' + ')));
      return row;
    }));
    get('recipe-variants').replaceChildren(...recipes.filter(entry => entry.output.id === selected.output.id && entry.id !== selected.id && (!worldFilter.value || entry.productionWorlds?.includes(worldFilter.value))).map(variant => {
      const row = node('li', '');
      row.append(link(variant, variant.station + ' · ' + variant.inputs.map(item => item.name).join(', ')));
      return row;
    }));
  }

  const recipeId = () => new URLSearchParams(location.search).get('recipe');
  function restoreLocation() {
    const world = new URLSearchParams(location.search).get('world');
    worldFilter.value = worlds.has(world) ? world : '';
    const category = new URLSearchParams(location.search).get('category');
    categoryFilter.value = categories.has(category) ? category : '';
    render(recipeId());
  }
  search.addEventListener('input', () => selected ? renderIndex() : render(recipeId()));
  function changeFilters() {
    const matches = matchingRecipes();
    const target = matches.find(recipe => recipe.id === selected?.id) ?? matches[0];
    history.pushState(null, '', recipeUrl(target, worldFilter.value));
    render(target?.id);
  }
  worldFilter.addEventListener('change', changeFilters);
  categoryFilter.addEventListener('change', changeFilters);
  get('main').addEventListener('click', event => {
    const anchor = event.target.closest('a[href^="?recipe="]');
    if (!anchor || event.button || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return;
    event.preventDefault();
    if (freight.contains(anchor)) { freight.open = false; categoryFilter.value = ''; worldFilter.value = ''; search.value = ''; }
    history.pushState(null, '', anchor.href);
    restoreLocation();
    const heading = get('recipe-name');
    heading.focus({ preventScroll: true });
    heading.scrollIntoView({ block: 'start' });
  });
  window.addEventListener('popstate', restoreLocation);
  restoreLocation();
  get('recipe-status').hidden = true;
} catch {
  get('recipe-status').textContent = 'The recipe catalogue could not be loaded. Refresh to try again.';
}
