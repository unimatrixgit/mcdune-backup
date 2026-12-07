import {equipmentTemplate} from './equipment-template-policy.mjs';
import {TOOL_TEMPLATES,CRAFTED_ELYTRA_TEMPLATE,elytraTemplate,ROCKET_TEMPLATES} from './tool-template-policy.mjs';
import {EVERYDAY_ITEMS} from './mining-tool-policy.mjs';
import {REFIT_UPGRADE_ITEMS} from './organisation-refit-policy.mjs';
import {STARTER_REPAIR_PARTS} from './starter-kit-policy.mjs';
export const ITEM_METADATA_POLICY='s1-item-metadata-v1';
// Existing Arrakis item definitions must survive every catalogue regeneration.
export const ECOLOGY_ITEM_TEMPLATES=Object.freeze([
 {id:'jerboa_raw_meat',quality:'uncommon',equipmentMark:3,itemClass:'consumable',material:'rabbit'},
 {id:'jerboa_cooked_meat',quality:'rare',equipmentMark:6,itemClass:'consumable',material:'cooked_rabbit'},
 {id:'jerboa_stew',quality:'very_rare',equipmentMark:9,itemClass:'consumable',material:'rabbit_stew'},
 {id:'jerboa_hide',quality:'common',equipmentMark:1,itemClass:'resource',material:'rabbit_hide'},
 {id:'jerboa_water_vial',quality:'rare',equipmentMark:6,itemClass:'consumable',material:'potion'},
 {id:'worm_memorial_bone',quality:'legendary',equipmentMark:14,itemClass:'resource',material:'bone'},
 {id:'jerboa_egg',quality:'uncommon',equipmentMark:3,itemClass:'weapon',material:'egg'},
 {id:'chukka_egg',quality:'common',equipmentMark:1,itemClass:'resource',material:'egg'},
 {id:'chukka_raw_meat',quality:'common',equipmentMark:1,itemClass:'consumable',material:'chicken'},
 {id:'chukka_cooked_meat',quality:'common',equipmentMark:2,itemClass:'consumable',material:'cooked_chicken'},
 {id:'dunesponge',quality:'common',equipmentMark:2,itemClass:'resource',material:'sponge'},
 {id:'dunesponge_filled',quality:'common',equipmentMark:2,itemClass:'resource',material:'wet_sponge'},
 {id:'farmers_bucket',quality:'rare',equipmentMark:7,itemClass:'resource',material:'water_bucket'},
 {id:'blood_vial',quality:'common',equipmentMark:1,itemClass:'resource',material:'potion'},
 {id:'water_of_life',quality:'very_rare',equipmentMark:7,itemClass:'consumable',material:'potion'}
]);
// Native item rarity is a baseline, not an enchantment multiplier or an issuance grant.
export const NATIVE_ITEM_GRADES=Object.freeze({
 COMMON:Object.freeze({quality:'common',equipmentMark:1}),
 UNCOMMON:Object.freeze({quality:'uncommon',equipmentMark:4}),
 RARE:Object.freeze({quality:'rare',equipmentMark:7}),
 EPIC:Object.freeze({quality:'very_rare',equipmentMark:10})
});
// Material-specific resource processing progression; custom templates retain their own grades.
export const MATERIAL_ITEM_GRADES=Object.freeze({
  "COAL_ORE": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "DEEPSLATE_COAL_ORE": {
    "quality": "uncommon",
    "equipmentMark": 5,
    "itemClass": "resource"
  },
  "COPPER_ORE": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "DEEPSLATE_COPPER_ORE": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "IRON_ORE": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "DEEPSLATE_IRON_ORE": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "REDSTONE_ORE": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "DEEPSLATE_REDSTONE_ORE": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "LAPIS_ORE": {
    "quality": "uncommon",
    "equipmentMark": 4,
    "itemClass": "resource"
  },
  "DEEPSLATE_LAPIS_ORE": {
    "quality": "uncommon",
    "equipmentMark": 4,
    "itemClass": "resource"
  },
  "GOLD_ORE": {
    "quality": "uncommon",
    "equipmentMark": 4,
    "itemClass": "resource"
  },
  "DEEPSLATE_GOLD_ORE": {
    "quality": "uncommon",
    "equipmentMark": 4,
    "itemClass": "resource"
  },
  "DIAMOND_ORE": {
    "quality": "rare",
    "equipmentMark": 7,
    "itemClass": "resource"
  },
  "DEEPSLATE_DIAMOND_ORE": {
    "quality": "rare",
    "equipmentMark": 7,
    "itemClass": "resource"
  },
  "EMERALD_ORE": {
    "quality": "rare",
    "equipmentMark": 7,
    "itemClass": "resource"
  },
  "DEEPSLATE_EMERALD_ORE": {
    "quality": "rare",
    "equipmentMark": 8,
    "itemClass": "resource"
  },
  "NETHER_QUARTZ_ORE": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "NETHER_GOLD_ORE": {
    "quality": "uncommon",
    "equipmentMark": 4,
    "itemClass": "resource"
  },
  "RAW_COPPER": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "RAW_IRON": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "RAW_GOLD": {
    "quality": "uncommon",
    "equipmentMark": 4,
    "itemClass": "resource"
  },
  "STONE": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "CHARCOAL": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "COPPER_INGOT": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "COAL": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "QUARTZ": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "REDSTONE": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "IRON_INGOT": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "LAPIS_LAZULI": {
    "quality": "uncommon",
    "equipmentMark": 4,
    "itemClass": "resource"
  },
  "GOLD_INGOT": {
    "quality": "uncommon",
    "equipmentMark": 4,
    "itemClass": "resource"
  },
  "DIAMOND": {
    "quality": "rare",
    "equipmentMark": 7,
    "itemClass": "resource"
  },
  "EMERALD": {
    "quality": "rare",
    "equipmentMark": 7,
    "itemClass": "resource"
  },
  "ANCIENT_DEBRIS": {
    "quality": "very_rare",
    "equipmentMark": 10,
    "itemClass": "resource"
  },
  "NETHERITE_SCRAP": {
    "quality": "very_rare",
    "equipmentMark": 10,
    "itemClass": "resource"
  },
  "NETHERITE_INGOT": {
    "quality": "very_rare",
    "equipmentMark": 11,
    "itemClass": "resource"
  },
  "BLAST_FURNACE": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "SMOKER": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "CARTOGRAPHY_TABLE": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "BREWING_STAND": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "COMPOSTER": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "BARREL": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "FLETCHING_TABLE": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "CAULDRON": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "LECTERN": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "STONECUTTER": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "LOOM": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "SMITHING_TABLE": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "GRINDSTONE": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "REDSTONE_BLOCK": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "REDSTONE_TORCH": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "REDSTONE_LAMP": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "REPEATER": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "COMPARATOR": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "PISTON": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "STICKY_PISTON": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "OBSERVER": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "DISPENSER": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "DROPPER": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "HOPPER": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "CRAFTER": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "LEVER": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "TRIPWIRE_HOOK": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "DAYLIGHT_DETECTOR": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "TARGET": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "TRAPPED_CHEST": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "TNT": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "RAIL": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "POWERED_RAIL": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "DETECTOR_RAIL": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "ACTIVATOR_RAIL": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "MINECART": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "CHEST_MINECART": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "FURNACE_MINECART": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "HOPPER_MINECART": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "TNT_MINECART": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "IRON_DOOR": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "IRON_TRAPDOOR": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "STONE_BUTTON": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "POLISHED_BLACKSTONE_BUTTON": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "STONE_PRESSURE_PLATE": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "POLISHED_BLACKSTONE_PRESSURE_PLATE": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "LIGHT_WEIGHTED_PRESSURE_PLATE": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "HEAVY_WEIGHTED_PRESSURE_PLATE": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "LIGHTNING_ROD": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "SCULK_SENSOR": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "CALIBRATED_SCULK_SENSOR": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "OAK_BUTTON": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "OAK_PRESSURE_PLATE": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "OAK_DOOR": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "OAK_TRAPDOOR": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "OAK_FENCE_GATE": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "SPRUCE_BUTTON": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "SPRUCE_PRESSURE_PLATE": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "SPRUCE_DOOR": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "SPRUCE_TRAPDOOR": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "SPRUCE_FENCE_GATE": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "BIRCH_BUTTON": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "BIRCH_PRESSURE_PLATE": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "BIRCH_DOOR": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "BIRCH_TRAPDOOR": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "BIRCH_FENCE_GATE": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "JUNGLE_BUTTON": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "JUNGLE_PRESSURE_PLATE": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "JUNGLE_DOOR": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "JUNGLE_TRAPDOOR": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "JUNGLE_FENCE_GATE": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "ACACIA_BUTTON": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "ACACIA_PRESSURE_PLATE": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "ACACIA_DOOR": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "ACACIA_TRAPDOOR": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "ACACIA_FENCE_GATE": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "DARK_OAK_BUTTON": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "DARK_OAK_PRESSURE_PLATE": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "DARK_OAK_DOOR": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "DARK_OAK_TRAPDOOR": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "DARK_OAK_FENCE_GATE": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "MANGROVE_BUTTON": {
    "quality": "uncommon",
    "equipmentMark": 4,
    "itemClass": "resource"
  },
  "MANGROVE_PRESSURE_PLATE": {
    "quality": "uncommon",
    "equipmentMark": 4,
    "itemClass": "resource"
  },
  "MANGROVE_DOOR": {
    "quality": "uncommon",
    "equipmentMark": 4,
    "itemClass": "resource"
  },
  "MANGROVE_TRAPDOOR": {
    "quality": "uncommon",
    "equipmentMark": 4,
    "itemClass": "resource"
  },
  "MANGROVE_FENCE_GATE": {
    "quality": "uncommon",
    "equipmentMark": 4,
    "itemClass": "resource"
  },
  "CHERRY_BUTTON": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "CHERRY_PRESSURE_PLATE": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "CHERRY_DOOR": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "CHERRY_TRAPDOOR": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "CHERRY_FENCE_GATE": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "PALE_OAK_BUTTON": {
    "quality": "rare",
    "equipmentMark": 6,
    "itemClass": "resource"
  },
  "PALE_OAK_PRESSURE_PLATE": {
    "quality": "rare",
    "equipmentMark": 6,
    "itemClass": "resource"
  },
  "PALE_OAK_DOOR": {
    "quality": "rare",
    "equipmentMark": 6,
    "itemClass": "resource"
  },
  "PALE_OAK_TRAPDOOR": {
    "quality": "rare",
    "equipmentMark": 6,
    "itemClass": "resource"
  },
  "PALE_OAK_FENCE_GATE": {
    "quality": "rare",
    "equipmentMark": 6,
    "itemClass": "resource"
  },
  "BAMBOO_BUTTON": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "BAMBOO_PRESSURE_PLATE": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "BAMBOO_DOOR": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "BAMBOO_TRAPDOOR": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "CRIMSON_BUTTON": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "CRIMSON_PRESSURE_PLATE": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "CRIMSON_DOOR": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "CRIMSON_TRAPDOOR": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "CRIMSON_FENCE_GATE": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "WARPED_BUTTON": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "WARPED_PRESSURE_PLATE": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "WARPED_DOOR": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "WARPED_TRAPDOOR": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "WARPED_FENCE_GATE": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "COPPER_DOOR": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "COPPER_TRAPDOOR": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "COPPER_BULB": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "EXPOSED_COPPER_DOOR": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "EXPOSED_COPPER_TRAPDOOR": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "EXPOSED_COPPER_BULB": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "WEATHERED_COPPER_DOOR": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "WEATHERED_COPPER_TRAPDOOR": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "WEATHERED_COPPER_BULB": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "OXIDIZED_COPPER_DOOR": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "OXIDIZED_COPPER_TRAPDOOR": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "OXIDIZED_COPPER_BULB": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "WAXED_COPPER_DOOR": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "WAXED_COPPER_TRAPDOOR": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "WAXED_COPPER_BULB": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "WAXED_EXPOSED_COPPER_DOOR": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "WAXED_EXPOSED_COPPER_TRAPDOOR": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "WAXED_EXPOSED_COPPER_BULB": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "WAXED_WEATHERED_COPPER_DOOR": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "WAXED_WEATHERED_COPPER_TRAPDOOR": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "WAXED_WEATHERED_COPPER_BULB": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "WAXED_OXIDIZED_COPPER_DOOR": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "WAXED_OXIDIZED_COPPER_TRAPDOOR": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "WAXED_OXIDIZED_COPPER_BULB": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "DIRT": {
    "quality": "common",
    "equipmentMark": 0,
    "itemClass": "resource"
  },
  "COARSE_DIRT": {
    "quality": "common",
    "equipmentMark": 0,
    "itemClass": "resource"
  },
  "ROOTED_DIRT": {
    "quality": "common",
    "equipmentMark": 0,
    "itemClass": "resource"
  },
  "GRASS_BLOCK": {
    "quality": "common",
    "equipmentMark": 0,
    "itemClass": "resource"
  },
  "SAND": {
    "quality": "common",
    "equipmentMark": 0,
    "itemClass": "resource"
  },
  "RED_SAND": {
    "quality": "common",
    "equipmentMark": 0,
    "itemClass": "resource"
  },
  "GRAVEL": {
    "quality": "common",
    "equipmentMark": 0,
    "itemClass": "resource"
  },
  "COBBLESTONE": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "COBBLED_DEEPSLATE": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "NETHERRACK": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "ENCHANTED_GOLDEN_APPLE": {
    "quality": "very_rare",
    "equipmentMark": 11,
    "itemClass": "resource"
  },
  "NETHERITE_SWORD": {
    "quality": "legendary",
    "equipmentMark": 12,
    "itemClass": "resource"
  },
  "NETHERITE_SHOVEL": {
    "quality": "legendary",
    "equipmentMark": 12,
    "itemClass": "resource"
  },
  "NETHERITE_PICKAXE": {
    "quality": "legendary",
    "equipmentMark": 12,
    "itemClass": "resource"
  },
  "NETHERITE_AXE": {
    "quality": "legendary",
    "equipmentMark": 12,
    "itemClass": "resource"
  },
  "NETHERITE_HOE": {
    "quality": "legendary",
    "equipmentMark": 12,
    "itemClass": "resource"
  },
  "NETHERITE_HELMET": {
    "quality": "legendary",
    "equipmentMark": 13,
    "itemClass": "resource"
  },
  "NETHERITE_CHESTPLATE": {
    "quality": "legendary",
    "equipmentMark": 13,
    "itemClass": "resource"
  },
  "NETHERITE_LEGGINGS": {
    "quality": "legendary",
    "equipmentMark": 13,
    "itemClass": "resource"
  },
  "NETHERITE_BOOTS": {
    "quality": "legendary",
    "equipmentMark": 13,
    "itemClass": "resource"
  },
  "ROTTEN_FLESH": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "FEATHER": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "RABBIT_HIDE": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "LEATHER": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "WHITE_WOOL": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "ORANGE_WOOL": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "MAGENTA_WOOL": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "LIGHT_BLUE_WOOL": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "YELLOW_WOOL": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "LIME_WOOL": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "PINK_WOOL": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "GRAY_WOOL": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "LIGHT_GRAY_WOOL": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "CYAN_WOOL": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "PURPLE_WOOL": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "BLUE_WOOL": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "BROWN_WOOL": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "GREEN_WOOL": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "RED_WOOL": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "BLACK_WOOL": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "BONE": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "STRING": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "GUNPOWDER": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "SPIDER_EYE": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "INK_SAC": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "RABBIT": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "CHICKEN": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "PORKCHOP": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "BEEF": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "MUTTON": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "COD": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "SALMON": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "TROPICAL_FISH": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "PUFFERFISH": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "SLIME_BALL": {
    "quality": "uncommon",
    "equipmentMark": 4,
    "itemClass": "resource"
  },
  "GLOW_INK_SAC": {
    "quality": "uncommon",
    "equipmentMark": 4,
    "itemClass": "resource"
  },
  "ARMADILLO_SCUTE": {
    "quality": "uncommon",
    "equipmentMark": 4,
    "itemClass": "resource"
  },
  "MAGMA_CREAM": {
    "quality": "uncommon",
    "equipmentMark": 5,
    "itemClass": "resource"
  },
  "COOKED_RABBIT": {
    "quality": "rare",
    "equipmentMark": 6,
    "itemClass": "resource"
  },
  "COOKED_CHICKEN": {
    "quality": "rare",
    "equipmentMark": 6,
    "itemClass": "resource"
  },
  "COOKED_PORKCHOP": {
    "quality": "rare",
    "equipmentMark": 6,
    "itemClass": "resource"
  },
  "COOKED_BEEF": {
    "quality": "rare",
    "equipmentMark": 6,
    "itemClass": "resource"
  },
  "COOKED_MUTTON": {
    "quality": "rare",
    "equipmentMark": 6,
    "itemClass": "resource"
  },
  "COOKED_COD": {
    "quality": "rare",
    "equipmentMark": 6,
    "itemClass": "resource"
  },
  "COOKED_SALMON": {
    "quality": "rare",
    "equipmentMark": 6,
    "itemClass": "resource"
  },
  "BLAZE_ROD": {
    "quality": "rare",
    "equipmentMark": 6,
    "itemClass": "resource"
  },
  "ENDER_PEARL": {
    "quality": "rare",
    "equipmentMark": 6,
    "itemClass": "resource"
  },
  "PRISMARINE_SHARD": {
    "quality": "rare",
    "equipmentMark": 6,
    "itemClass": "resource"
  },
  "PRISMARINE_CRYSTALS": {
    "quality": "rare",
    "equipmentMark": 7,
    "itemClass": "resource"
  },
  "PHANTOM_MEMBRANE": {
    "quality": "rare",
    "equipmentMark": 7,
    "itemClass": "resource"
  },
  "TURTLE_SCUTE": {
    "quality": "rare",
    "equipmentMark": 7,
    "itemClass": "resource"
  },
  "GHAST_TEAR": {
    "quality": "rare",
    "equipmentMark": 8,
    "itemClass": "resource"
  },
  "RABBIT_FOOT": {
    "quality": "rare",
    "equipmentMark": 8,
    "itemClass": "resource"
  },
  "SHULKER_SHELL": {
    "quality": "rare",
    "equipmentMark": 8,
    "itemClass": "resource"
  },
  "BREEZE_ROD": {
    "quality": "very_rare",
    "equipmentMark": 9,
    "itemClass": "resource"
  },
  "NAUTILUS_SHELL": {
    "quality": "very_rare",
    "equipmentMark": 9,
    "itemClass": "resource"
  },
  "SPONGE": {
    "quality": "very_rare",
    "equipmentMark": 10,
    "itemClass": "resource"
  },
  "WET_SPONGE": {
    "quality": "very_rare",
    "equipmentMark": 10,
    "itemClass": "resource"
  },
  "WITHER_SKELETON_SKULL": {
    "quality": "very_rare",
    "equipmentMark": 10,
    "itemClass": "resource"
  },
  "NETHER_STAR": {
    "quality": "very_rare",
    "equipmentMark": 11,
    "itemClass": "resource"
  },
  "HEAVY_CORE": {
    "quality": "very_rare",
    "equipmentMark": 12,
    "itemClass": "resource"
  },
  "COPPER_BLOCK": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "IRON_BLOCK": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "GOLD_BLOCK": {
    "quality": "uncommon",
    "equipmentMark": 5,
    "itemClass": "resource"
  },
  "NETHERITE_BLOCK": {
    "quality": "very_rare",
    "equipmentMark": 11,
    "itemClass": "resource"
  },
  "LAPIS_BLOCK": {
    "quality": "uncommon",
    "equipmentMark": 5,
    "itemClass": "resource"
  },
  "EMERALD_BLOCK": {
    "quality": "rare",
    "equipmentMark": 8,
    "itemClass": "resource"
  },
  "DIAMOND_BLOCK": {
    "quality": "rare",
    "equipmentMark": 8,
    "itemClass": "resource"
  },
  "COAL_BLOCK": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "BLAZE_POWDER": {
    "quality": "rare",
    "equipmentMark": 7,
    "itemClass": "resource"
  },
  "BONE_MEAL": {
    "quality": "uncommon",
    "equipmentMark": 4,
    "itemClass": "resource"
  },
  "FERMENTED_SPIDER_EYE": {
    "quality": "uncommon",
    "equipmentMark": 4,
    "itemClass": "resource"
  },
  "ENDER_EYE": {
    "quality": "rare",
    "equipmentMark": 8,
    "itemClass": "resource"
  },
  "SLIME_BLOCK": {
    "quality": "uncommon",
    "equipmentMark": 5,
    "itemClass": "resource"
  },
  "BONE_BLOCK": {
    "quality": "uncommon",
    "equipmentMark": 5,
    "itemClass": "resource"
  },
  "MAGMA_BLOCK": {
    "quality": "rare",
    "equipmentMark": 6,
    "itemClass": "resource"
  },
  "FIRE_CHARGE": {
    "quality": "rare",
    "equipmentMark": 8,
    "itemClass": "resource"
  },
  "LEAD": {
    "quality": "uncommon",
    "equipmentMark": 5,
    "itemClass": "resource"
  },
  "END_CRYSTAL": {
    "quality": "very_rare",
    "equipmentMark": 9,
    "itemClass": "resource"
  },
  "BEACON": {
    "quality": "legendary",
    "equipmentMark": 12,
    "itemClass": "resource"
  },
  "PRISMARINE": {
    "quality": "rare",
    "equipmentMark": 7,
    "itemClass": "resource"
  },
  "PRISMARINE_BRICKS": {
    "quality": "rare",
    "equipmentMark": 7,
    "itemClass": "resource"
  },
  "DARK_PRISMARINE": {
    "quality": "rare",
    "equipmentMark": 7,
    "itemClass": "resource"
  },
  "SEA_LANTERN": {
    "quality": "rare",
    "equipmentMark": 8,
    "itemClass": "resource"
  },
  "SHULKER_BOX": {
    "quality": "very_rare",
    "equipmentMark": 9,
    "itemClass": "resource"
  },
  "WIND_CHARGE": {
    "quality": "very_rare",
    "equipmentMark": 10,
    "itemClass": "resource"
  },
  "MACE": {
    "quality": "legendary",
    "equipmentMark": 13,
    "itemClass": "weapon"
  },
  "TURTLE_HELMET": {
    "quality": "rare",
    "equipmentMark": 8,
    "itemClass": "equipment"
  },
  "OAK_PLANKS": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "OAK_STAIRS": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "OAK_SLAB": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "OAK_FENCE": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "OAK_SIGN": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "SPRUCE_PLANKS": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "SPRUCE_STAIRS": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "SPRUCE_SLAB": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "SPRUCE_FENCE": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "SPRUCE_SIGN": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "BIRCH_PLANKS": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "BIRCH_STAIRS": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "BIRCH_SLAB": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "BIRCH_FENCE": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "BIRCH_SIGN": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "JUNGLE_PLANKS": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "JUNGLE_STAIRS": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "JUNGLE_SLAB": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "JUNGLE_FENCE": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "JUNGLE_SIGN": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "ACACIA_PLANKS": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "ACACIA_STAIRS": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "ACACIA_SLAB": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "ACACIA_FENCE": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "ACACIA_SIGN": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "DARK_OAK_PLANKS": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "DARK_OAK_STAIRS": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "DARK_OAK_SLAB": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "DARK_OAK_FENCE": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "DARK_OAK_SIGN": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "MANGROVE_PLANKS": {
    "quality": "uncommon",
    "equipmentMark": 4,
    "itemClass": "resource"
  },
  "MANGROVE_STAIRS": {
    "quality": "uncommon",
    "equipmentMark": 4,
    "itemClass": "resource"
  },
  "MANGROVE_SLAB": {
    "quality": "uncommon",
    "equipmentMark": 4,
    "itemClass": "resource"
  },
  "MANGROVE_FENCE": {
    "quality": "uncommon",
    "equipmentMark": 4,
    "itemClass": "resource"
  },
  "MANGROVE_SIGN": {
    "quality": "uncommon",
    "equipmentMark": 4,
    "itemClass": "resource"
  },
  "CHERRY_PLANKS": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "CHERRY_STAIRS": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "CHERRY_SLAB": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "CHERRY_FENCE": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "CHERRY_SIGN": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "PALE_OAK_PLANKS": {
    "quality": "rare",
    "equipmentMark": 6,
    "itemClass": "resource"
  },
  "PALE_OAK_STAIRS": {
    "quality": "rare",
    "equipmentMark": 6,
    "itemClass": "resource"
  },
  "PALE_OAK_SLAB": {
    "quality": "rare",
    "equipmentMark": 6,
    "itemClass": "resource"
  },
  "PALE_OAK_FENCE": {
    "quality": "rare",
    "equipmentMark": 6,
    "itemClass": "resource"
  },
  "PALE_OAK_SIGN": {
    "quality": "rare",
    "equipmentMark": 6,
    "itemClass": "resource"
  },
  "CRIMSON_PLANKS": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "CRIMSON_STAIRS": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "CRIMSON_SLAB": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "CRIMSON_FENCE": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "CRIMSON_SIGN": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "WARPED_PLANKS": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "WARPED_STAIRS": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "WARPED_SLAB": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "WARPED_FENCE": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "WARPED_SIGN": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "BAMBOO_PLANKS": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "BAMBOO_STAIRS": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "BAMBOO_SLAB": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "BAMBOO_SIGN": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "COPPER_NUGGET": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "IRON_NUGGET": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "GOLD_NUGGET": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "RAW_COPPER_BLOCK": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "RAW_IRON_BLOCK": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "RAW_GOLD_BLOCK": {
    "quality": "uncommon",
    "equipmentMark": 5,
    "itemClass": "resource"
  },
  "DEEPSLATE": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "GRANITE": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "DIORITE": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "ANDESITE": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "TUFF": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "CALCITE": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "DRIPSTONE_BLOCK": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "BASALT": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "BLACKSTONE": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "END_STONE": {
    "quality": "uncommon",
    "equipmentMark": 4,
    "itemClass": "resource"
  },
  "SANDSTONE": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "RED_SANDSTONE": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "OBSIDIAN": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "CRYING_OBSIDIAN": {
    "quality": "uncommon",
    "equipmentMark": 5,
    "itemClass": "resource"
  },
  "OAK_LOG": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "OAK_WOOD": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "OAK_HANGING_SIGN": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "OAK_BOAT": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "OAK_CHEST_BOAT": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "STRIPPED_OAK_LOG": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "STRIPPED_OAK_WOOD": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "BIRCH_LOG": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "BIRCH_WOOD": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "BIRCH_HANGING_SIGN": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "BIRCH_BOAT": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "BIRCH_CHEST_BOAT": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "STRIPPED_BIRCH_LOG": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "STRIPPED_BIRCH_WOOD": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "SPRUCE_LOG": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "SPRUCE_WOOD": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "SPRUCE_HANGING_SIGN": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "SPRUCE_BOAT": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "SPRUCE_CHEST_BOAT": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "STRIPPED_SPRUCE_LOG": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "STRIPPED_SPRUCE_WOOD": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "JUNGLE_LOG": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "JUNGLE_WOOD": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "JUNGLE_HANGING_SIGN": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "JUNGLE_BOAT": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "JUNGLE_CHEST_BOAT": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "STRIPPED_JUNGLE_LOG": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "STRIPPED_JUNGLE_WOOD": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "ACACIA_LOG": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "ACACIA_WOOD": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "ACACIA_HANGING_SIGN": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "ACACIA_BOAT": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "ACACIA_CHEST_BOAT": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "STRIPPED_ACACIA_LOG": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "STRIPPED_ACACIA_WOOD": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "DARK_OAK_LOG": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "DARK_OAK_WOOD": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "DARK_OAK_HANGING_SIGN": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "DARK_OAK_BOAT": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "DARK_OAK_CHEST_BOAT": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "STRIPPED_DARK_OAK_LOG": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "STRIPPED_DARK_OAK_WOOD": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "CHERRY_LOG": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "CHERRY_WOOD": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "CHERRY_HANGING_SIGN": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "CHERRY_BOAT": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "CHERRY_CHEST_BOAT": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "STRIPPED_CHERRY_LOG": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "STRIPPED_CHERRY_WOOD": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "MANGROVE_LOG": {
    "quality": "uncommon",
    "equipmentMark": 4,
    "itemClass": "resource"
  },
  "MANGROVE_WOOD": {
    "quality": "uncommon",
    "equipmentMark": 4,
    "itemClass": "resource"
  },
  "MANGROVE_HANGING_SIGN": {
    "quality": "uncommon",
    "equipmentMark": 4,
    "itemClass": "resource"
  },
  "MANGROVE_BOAT": {
    "quality": "uncommon",
    "equipmentMark": 4,
    "itemClass": "resource"
  },
  "MANGROVE_CHEST_BOAT": {
    "quality": "uncommon",
    "equipmentMark": 4,
    "itemClass": "resource"
  },
  "STRIPPED_MANGROVE_LOG": {
    "quality": "uncommon",
    "equipmentMark": 4,
    "itemClass": "resource"
  },
  "STRIPPED_MANGROVE_WOOD": {
    "quality": "uncommon",
    "equipmentMark": 4,
    "itemClass": "resource"
  },
  "PALE_OAK_LOG": {
    "quality": "rare",
    "equipmentMark": 6,
    "itemClass": "resource"
  },
  "PALE_OAK_WOOD": {
    "quality": "rare",
    "equipmentMark": 6,
    "itemClass": "resource"
  },
  "PALE_OAK_HANGING_SIGN": {
    "quality": "rare",
    "equipmentMark": 6,
    "itemClass": "resource"
  },
  "PALE_OAK_BOAT": {
    "quality": "rare",
    "equipmentMark": 6,
    "itemClass": "resource"
  },
  "PALE_OAK_CHEST_BOAT": {
    "quality": "rare",
    "equipmentMark": 6,
    "itemClass": "resource"
  },
  "STRIPPED_PALE_OAK_LOG": {
    "quality": "rare",
    "equipmentMark": 6,
    "itemClass": "resource"
  },
  "STRIPPED_PALE_OAK_WOOD": {
    "quality": "rare",
    "equipmentMark": 6,
    "itemClass": "resource"
  },
  "CRIMSON_STEM": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "CRIMSON_HYPHAE": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "CRIMSON_HANGING_SIGN": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "STRIPPED_CRIMSON_STEM": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "STRIPPED_CRIMSON_HYPHAE": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "WARPED_STEM": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "WARPED_HYPHAE": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "WARPED_HANGING_SIGN": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "STRIPPED_WARPED_STEM": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "STRIPPED_WARPED_HYPHAE": {
    "quality": "uncommon",
    "equipmentMark": 3,
    "itemClass": "resource"
  },
  "BAMBOO_HANGING_SIGN": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "STRIPPED_BAMBOO_LOG": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "STRIPPED_BAMBOO_WOOD": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "BAMBOO_BLOCK": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "STRIPPED_BAMBOO_BLOCK": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "BAMBOO_MOSAIC": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "BAMBOO_MOSAIC_STAIRS": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "BAMBOO_MOSAIC_SLAB": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "BAMBOO_RAFT": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "BAMBOO_CHEST_RAFT": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "STONE_BRICKS": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "CRACKED_STONE_BRICKS": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "MOSSY_STONE_BRICKS": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "CHISELED_STONE_BRICKS": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "STONE_BRICK_STAIRS": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "STONE_BRICK_SLAB": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "STONE_BRICK_WALL": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "DEEPSLATE_BRICKS": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "DEEPSLATE_TILES": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "POLISHED_GRANITE": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "POLISHED_DIORITE": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "POLISHED_ANDESITE": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "POLISHED_BASALT": {
    "quality": "common",
    "equipmentMark": 2,
    "itemClass": "resource"
  },
  "BAMBOO_FENCE": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  },
  "BAMBOO_FENCE_GATE": {
    "quality": "common",
    "equipmentMark": 1,
    "itemClass": "resource"
  }
});
export const ITEM_CLASSES=Object.freeze(['resource','equipment','mining-tool','weapon','menu','consumable','flight-equipment','flight-consumable','relic']);
export function itemMetadata({quality,equipmentMark,itemClass='resource'}={}){
 if(!['common','uncommon','rare','very_rare','legendary','mythic','relic'].includes(quality)||!ITEM_CLASSES.includes(itemClass))throw TypeError('Choose a registered item class and quality.');
 if(quality==='relic'||itemClass==='relic'){
  if(quality!=='relic'||itemClass!=='relic'||equipmentMark!=='infinite')throw TypeError('Relics use the separate infinite mark.');
 }else if(!Number.isInteger(equipmentMark)||equipmentMark<0||equipmentMark>14)throw TypeError('Choose MK0–MK14.');
 return {policy:ITEM_METADATA_POLICY,quality,equipmentMark,itemClass};
}
export function itemTemplateCatalogue(){
 const rows=[...TOOL_TEMPLATES,CRAFTED_ELYTRA_TEMPLATE,...ROCKET_TEMPLATES,...REFIT_UPGRADE_ITEMS.map(t=>({...t,itemClass:'resource'})),...['basic','merged'].map(elytraTemplate),
  ...Object.values(EVERYDAY_ITEMS).map(t=>({...t,material:t.itemClass==='menu'?'paper':'orange_dye'}))];
 const qualities=['common','uncommon','rare','very_rare','legendary'];
 for(let mark=0;mark<=14;mark++){
  const quality=qualities[Math.floor(mark/3)];
  for(const slot of Object.keys(equipmentTemplate({quality,mark}).enchantments))rows.push({id:`dr_s1_${quality}_mk${mark}_${slot}`,material:'netherite_'+slot,quality,equipmentMark:mark,itemClass:'equipment'});
 }
 for(const slot of ['helmet','chestplate','leggings','boots'])rows.push({id:`dr_s1_mythic_mk14_${slot}`,material:'netherite_'+slot,quality:'mythic',equipmentMark:14,itemClass:'equipment'});
 rows.push(...ECOLOGY_ITEM_TEMPLATES,...STARTER_REPAIR_PARTS.map(t=>({id:t.id,material:t.material.replace('minecraft:',''),quality:'uncommon',equipmentMark:1,itemClass:'resource'})));
 return {policy:ITEM_METADATA_POLICY,nativeRarity:NATIVE_ITEM_GRADES,templates:Object.fromEntries(rows.map(t=>[t.id,{...itemMetadata(t),material:t.material}])),materialGrades:MATERIAL_ITEM_GRADES};
}
