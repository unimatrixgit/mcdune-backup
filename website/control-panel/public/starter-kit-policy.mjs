// Shared starter/repair data. Physical inventory events are supplied by the game.
export const STARTER_KIT_POLICY=Object.freeze({version:1,tier:'Q0',remainingDurabilityBps:5000,repairDefinitionId:'S1-H-02',acquisitionDefinitionId:'S1-H-01',replacementCount:1});
export const STARTER_REPAIR_PARTS=Object.freeze([
 Object.freeze({world:'sigma_draconis_iv',mob:'SKELETON',dropChance:0.05,id:'starter-repair-plate-v1',name:'Repair plate',material:'minecraft:iron_ingot',art:'minecraft-items/iron_ingot.png',quantity:1,purpose:'Restore the damaged protective plates.'}),
 Object.freeze({world:'kaitain',mob:'COW',dropChance:0.05,id:'starter-binding-patch-v1',name:'Binding patch',material:'minecraft:leather',art:'minecraft-items/leather_chestplate.png',quantity:1,purpose:'Seal and bind the worn stillsuit fabric.'}),
 Object.freeze({world:'caladan',mob:'DROWNED',dropChance:0.05,id:'starter-tool-fitting-v1',name:'Tool fitting',material:'minecraft:copper_ingot',art:'minecraft-items/copper_ingot.png',quantity:1,purpose:'Replace the worn equipment fittings.'}),
 Object.freeze({world:'giedi_prime',mob:'PIGLIN',dropChance:0.05,id:'starter-calibration-piece-v1',name:'Calibration piece',material:'minecraft:quartz',art:'minecraft-items/quartz.png',quantity:1,purpose:'Calibrate the repaired suit systems.'})
]);
export const STARTER_REPAIR_REWARD=Object.freeze({kind:'starter-kit-replacement',policyVersion:STARTER_KIT_POLICY.version,quantity:STARTER_KIT_POLICY.replacementCount});
