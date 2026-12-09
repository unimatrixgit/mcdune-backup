package com.dunerealms.jarvis;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Optional;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;

/** Native per-recipe remainder slots for water/filled bottles and stews. No manual inventory grants. */
final class RegionalCraftRemainders {
    private final Object manager;
    private final Object recipeRegistry;
    private final Class<?> craftingRecipe;
    private final Method keyOf, lookup, add, remove, valueOf, size, stackAt, toBukkit, toNative;
    private final java.lang.reflect.Constructor<?> holder;

    RegionalCraftRemainders() throws ReflectiveOperationException {
        var server=Class.forName("net.minecraft.server.MinecraftServer");
        var managerType=Class.forName("net.minecraft.world.item.crafting.RecipeManager");
        var holderType=Class.forName("net.minecraft.world.item.crafting.RecipeHolder");
        var resourceKey=Class.forName("net.minecraft.resources.ResourceKey");
        var recipeType=Class.forName("net.minecraft.world.item.crafting.Recipe");
        var input=Class.forName("net.minecraft.world.item.crafting.CraftingInput");
        var stack=Class.forName("net.minecraft.world.item.ItemStack");
        var item=Class.forName("org.bukkit.craftbukkit.inventory.CraftItemStack");
        craftingRecipe=Class.forName("net.minecraft.world.item.crafting.CraftingRecipe");
        manager=server.getMethod("getRecipeManager").invoke(server.getMethod("getServer").invoke(null));
        recipeRegistry=Class.forName("net.minecraft.core.registries.Registries").getField("RECIPE").get(null);
        keyOf=Class.forName("org.bukkit.craftbukkit.util.CraftNamespacedKey").getMethod("toResourceKey",resourceKey,NamespacedKey.class);
        lookup=managerType.getMethod("byKey",resourceKey);
        add=managerType.getMethod("addRecipe",holderType);
        remove=managerType.getMethod("removeRecipe",resourceKey);
        valueOf=holderType.getMethod("value");
        holder=holderType.getConstructor(resourceKey,recipeType);
        size=input.getMethod("size");
        stackAt=input.getMethod("getItem",int.class);
        toBukkit=item.getMethod("asBukkitCopy",stack);
        toNative=item.getMethod("asNMSCopy",ItemStack.class);
    }

    void install(NamespacedKey name, ItemStack result) throws ReflectiveOperationException {
        install(name,result,null);
    }

    void install(NamespacedKey name, ItemStack result, ItemStack tar) throws ReflectiveOperationException {
        Object key=keyOf.invoke(null,recipeRegistry,name);
        Object originalHolder=((Optional<?>)lookup.invoke(manager,key)).orElseThrow();
        Object original=valueOf.invoke(originalHolder);
        if(!craftingRecipe.isInstance(original))throw new IllegalArgumentException("Expected regional native craft recipe");
        Object wrapped=Proxy.newProxyInstance(craftingRecipe.getClassLoader(),new Class<?>[]{craftingRecipe},(p,method,args)->{
            try {
                Object outcome=method.invoke(original,args);
                if(method.getName().equals("getRemainingItems")){
                    @SuppressWarnings("unchecked") List<Object> remainder=(List<Object>)outcome;
                    Object input=args[0];
                    int slots=(Integer)size.invoke(input);
                    int reusedBottles=filledGlass(result.getType())?result.getAmount():0;
                    var sources=new Material[slots];
                    var sweetenerBottles = new boolean[slots];
                    for(int i=0;i<slots;i++){
                        var source=(ItemStack)toBukkit.invoke(null,stackAt.invoke(input,i));
                        sources[i]=source.getType();
                        if (tar!=null&&source.hasItemMeta()&&"coal_particles".equals(source.getItemMeta()
                            .getPersistentDataContainer().get(RegionalFoodItem.ENGINE_ID,org.bukkit.persistence.PersistentDataType.STRING))) {
                            remainder.set(i,toNative.invoke(null,tar.asOne()));
                        }
                        sweetenerBottles[i] = RegionalFoodStations.kaitainHoney(source);
                        if(sources[i]==Material.GLASS_BOTTLE&&reusedBottles>0)reusedBottles--;
                    }
                    for(int i=0;i<slots;i++){
                        var nativeRemainder=(ItemStack)toBukkit.invoke(null,remainder.get(i));
                        if(reusedBottles>0&&!sweetenerBottles[i]&&filledGlass(sources[i])
                            &&(nativeRemainder.isEmpty()||nativeRemainder.getType()==Material.GLASS_BOTTLE)){
                            remainder.set(i,toNative.invoke(null,new ItemStack(Material.AIR)));
                            reusedBottles--;
                            continue;
                        }
                        if(!nativeRemainder.isEmpty())continue;
                        Material container = sweetenerBottles[i] ? Material.GLASS_BOTTLE : container(sources[i]);
                        if(container!=null)remainder.set(i,toNative.invoke(null,new ItemStack(container)));
                    }
                }
                return outcome;
            }catch(InvocationTargetException failure){throw failure.getCause();}
        });
        if(!Boolean.TRUE.equals(remove.invoke(manager,key)))throw new IllegalStateException("Could not replace regional craft recipe");
        try {add.invoke(manager,holder.newInstance(key,wrapped));}
        catch(ReflectiveOperationException|RuntimeException failure){
            add.invoke(manager,originalHolder);
            throw failure;
        }
    }

    static boolean filledGlass(Material material) {
        return material==Material.POTION||material==Material.HONEY_BOTTLE;
    }

    static Material container(Material input) {
        return switch(input){
            case POTION->Material.GLASS_BOTTLE;
            case MUSHROOM_STEW,RABBIT_STEW,BEETROOT_SOUP,SUSPICIOUS_STEW->Material.BOWL;
            default->null;
        };
    }
}
