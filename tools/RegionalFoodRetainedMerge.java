import java.nio.file.*;
import java.util.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

public final class RegionalFoodRetainedMerge {
    static ClassNode read(Path file) throws Exception {
        var node=new ClassNode();
        new ClassReader(Files.readAllBytes(file)).accept(node, ClassReader.SKIP_DEBUG);
        return node;
    }
    static String key(MethodNode method){return method.name+method.desc;}
    static String key(FieldNode field){return field.name+":"+field.desc;}
    static byte[] image(MethodNode method){
        var writer=new ClassWriter(0);
        writer.visit(Opcodes.V21,0,"MethodImage",null,"java/lang/Object",null);
        method.accept(writer);
        writer.visitEnd();
        return writer.toByteArray();
    }
    static byte[] image(FieldNode field){
        var writer=new ClassWriter(0);
        writer.visit(Opcodes.V21,0,"FieldImage",null,"java/lang/Object",null);
        field.accept(writer);
        writer.visitEnd();
        return writer.toByteArray();
    }
    static <T> Map<String,T> indexed(List<T> values,java.util.function.Function<T,String> key){
        var index=new LinkedHashMap<String,T>();
        for(var value:values)if(index.putIfAbsent(key.apply(value),value)!=null)throw new IllegalArgumentException("Duplicate class member");
        return index;
    }
    static <T> void splice(List<T> retained,List<T> before,List<T> after,
        java.util.function.Function<T,String> key,java.util.function.Function<T,byte[]> image){
        var baseline=indexed(before,key);
        var donor=indexed(after,key);
        var actual=indexed(retained,key);
        var names=new LinkedHashSet<>(baseline.keySet());
        names.addAll(donor.keySet());
        for(var name:names){
            T previous=baseline.get(name), replacement=donor.get(name), installed=actual.get(name);
            if(previous!=null&&replacement!=null&&Arrays.equals(image.apply(previous),image.apply(replacement))) continue;
            if(installed!=null&&replacement!=null&&Arrays.equals(image.apply(installed),image.apply(replacement))) continue;
            if(previous==null&&installed!=null||previous!=null&&(installed==null||!Arrays.equals(image.apply(previous),image.apply(installed))))
                throw new IllegalStateException("Retained member differs from the source preimage: "+name);
            if(installed!=null)retained.remove(installed);
            if(replacement!=null)retained.add(replacement);
        }
    }
    static MethodNode method(ClassNode node,String name,String descriptor){
        return node.methods.stream().filter(m->m.name.equals(name)&&m.desc.equals(descriptor)).findFirst().orElseThrow();
    }
    static void copySelected(ClassNode actual,ClassNode donor,java.util.function.Predicate<MethodNode> selector){
        var selected=donor.methods.stream().filter(selector).toList();
        if(selected.isEmpty())throw new IllegalStateException("No selected source methods");
        actual.methods.removeIf(selector);
        actual.methods.addAll(selected);
    }
    static AbstractInsnNode call(MethodNode method,String owner,String name,boolean required){
        var nodes=Arrays.stream(method.instructions.toArray()).filter(node->node instanceof MethodInsnNode target
            &&target.owner.equals(owner)&&target.name.equals(name)).toList();
        if(nodes.size()>1||required&&nodes.size()!=1)throw new IllegalStateException("Unexpected call anchor: "+owner+"."+name);
        return nodes.isEmpty()?null:nodes.getFirst();
    }
    static void callStatement(InsnList list,String owner,String method,String descriptor,int local){
        list.add(new VarInsnNode(Opcodes.ALOAD,local));
        list.add(new MethodInsnNode(Opcodes.INVOKESTATIC,owner,method,descriptor,false));
    }
    static void bootstrap(ClassNode actual){
        String pkg="com/dunerealms/jarvis/";
        var enable=method(actual,"onEnable","()V");
        var anchor=call(enable,pkg+"WorldDefaults","start",true);
        var added=new InsnList();
        for(String helper:List.of("GoldenBuilding","CaneHarvestOrigins"))
            callStatement(added,pkg+helper,"start","(Lorg/bukkit/plugin/Plugin;)V",0);
        enable.instructions.insert(anchor,added);
        var anvil=call(enable,pkg+"ElytraAnvil","register",false);
        if(anvil!=null){
            var repair=new InsnList();
            repair.add(new VarInsnNode(Opcodes.ALOAD,0));
            repair.add(new VarInsnNode(Opcodes.ALOAD,0));
            repair.add(new FieldInsnNode(Opcodes.GETFIELD,actual.name,"exchangeInventory","L"+pkg+"ExchangeInventory;"));
            repair.add(new MethodInsnNode(Opcodes.INVOKESTATIC,pkg+"WingedStillsuitRepair","start",
                "(Lorg/bukkit/plugin/java/JavaPlugin;L"+pkg+"ExchangeInventory;)V",false));
            enable.instructions.insert(anvil,repair);
        }
        enable.maxStack=Math.max(enable.maxStack,2);
    }
    static void metadata(ClassNode actual,ClassNode donor){
        var stamp=method(actual,"stamp","(Lorg/bukkit/inventory/ItemStack;)Z");
        var getter=Arrays.stream(stamp.instructions.toArray()).filter(node->node instanceof MethodInsnNode target
            &&target.owner.equals("org/bukkit/inventory/ItemStack")&&target.name.equals("getItemMeta")).findFirst().orElseThrow();
        if(!(getter.getNext() instanceof VarInsnNode store)||store.getOpcode()!=Opcodes.ASTORE)
            throw new IllegalStateException("Unrecognised native metadata anchor");
        var injected=new InsnList();
        injected.add(new VarInsnNode(Opcodes.ALOAD,1));
        callStatement(injected,"com/dunerealms/jarvis/RegionalStackRules","apply",
            "(Lorg/bukkit/inventory/ItemStack;Lorg/bukkit/inventory/meta/ItemMeta;)V",store.var);
        stamp.instructions.insert(store,injected);
        stamp.maxStack=Math.max(stamp.maxStack,2);
        copySelected(actual,donor,m->m.name.equals("filledBottle"));
    }
    static void salusaOrigin(ClassNode actual){
        var label=method(actual,"label","(Ljava/lang/String;)Ljava/lang/String;");
        if(Arrays.stream(label.instructions.toArray()).anyMatch(node->node instanceof LdcInsnNode constant
            &&"salusa_secundus".equals(constant.cst)))return;
        var added=new InsnList();
        added.add(new LdcInsnNode("salusa_secundus"));added.add(new VarInsnNode(Opcodes.ALOAD,0));
        added.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL,"java/lang/String","equals","(Ljava/lang/Object;)Z",false));
        var next=new LabelNode();
        added.add(new JumpInsnNode(Opcodes.IFEQ,next));added.add(new LdcInsnNode("Salusa Secundus"));
        added.add(new InsnNode(Opcodes.ARETURN));added.add(next);
        added.add(new FrameNode(Opcodes.F_SAME,0,null,0,null));
        label.instructions.insert(added);label.maxStack=Math.max(label.maxStack,2);
    }
    static void kaitain(ClassNode actual,ClassNode donor){
        copySelected(actual,donor,m->Set.of("kaitainMushrooms","kaitainBiome","addKaitainBiome","kaitainMushroomSurface").contains(m.name));
        var biome=method(actual,"biome","(Lorg/bukkit/generator/WorldInfo;IIILjava/lang/String;)Lorg/bukkit/block/Biome;");
        var extra=new InsnList();
        extra.add(new VarInsnNode(Opcodes.ALOAD,0));extra.add(new VarInsnNode(Opcodes.ILOAD,1));
        extra.add(new VarInsnNode(Opcodes.ILOAD,3));
        callStatement(extra,actual.name,"kaitainBiome","(Lorg/bukkit/generator/WorldInfo;IILjava/lang/String;)Lorg/bukkit/block/Biome;",4);
        var next=new LabelNode();
        extra.add(new InsnNode(Opcodes.DUP));extra.add(new JumpInsnNode(Opcodes.IFNULL,next));extra.add(new InsnNode(Opcodes.ARETURN));
        extra.add(next);extra.add(new FrameNode(Opcodes.F_SAME1,0,null,1,new Object[]{"org/bukkit/block/Biome"}));extra.add(new InsnNode(Opcodes.POP));
        biome.instructions.insert(extra);biome.maxStack=Math.max(biome.maxStack,4);
        var biomes=method(actual,"biomes","(Ljava/lang/String;)Ljava/util/List;");
        for(var ins:biomes.instructions.toArray())if(ins.getOpcode()==Opcodes.ARETURN){
            var append=new InsnList();
            callStatement(append,actual.name,"addKaitainBiome","(Ljava/util/List;Ljava/lang/String;)Ljava/util/List;",0);
            biomes.instructions.insertBefore(ins,append);
        }
        biomes.maxStack=Math.max(biomes.maxStack,2);
        var generate=method(actual,"generate","(Lorg/bukkit/generator/WorldInfo;Ljava/util/Random;IILorg/bukkit/generator/ChunkGenerator$ChunkData;Ljava/lang/String;)V");
        for(var ins:generate.instructions.toArray())if(ins.getOpcode()==Opcodes.RETURN){
            var surface=new InsnList();
            surface.add(new VarInsnNode(Opcodes.ALOAD,0));surface.add(new VarInsnNode(Opcodes.ILOAD,2));
            surface.add(new VarInsnNode(Opcodes.ILOAD,3));surface.add(new VarInsnNode(Opcodes.ALOAD,4));
            callStatement(surface,actual.name,"kaitainMushroomSurface",
                "(Lorg/bukkit/generator/WorldInfo;IILorg/bukkit/generator/ChunkGenerator$ChunkData;Ljava/lang/String;)V",5);
            generate.instructions.insertBefore(ins,surface);
        }
        generate.maxStack=Math.max(generate.maxStack,5);
    }
    public static void main(String[] args) throws Exception {
        var actual=read(Path.of(args[0]));
        var before=read(Path.of(args[1]));
        var after=read(Path.of(args[2]));
        if(!actual.name.equals(before.name)||!actual.name.equals(after.name)||!Objects.equals(before.superName,after.superName)
            ||!Objects.equals(before.interfaces,after.interfaces))
            throw new IllegalArgumentException("Class identity or hierarchy changed");
        switch(args[4]){
            case "bootstrap" -> bootstrap(actual);
            case "metadata" -> metadata(actual,after);
            case "repair" -> copySelected(actual,after,m->m.name.equals("restoreWingedStillsuit")||m.name.startsWith("lambda$restoreWingedStillsuit$"));
            case "cookbook" -> copySelected(actual,after,m->m.name.equals("regionalCookbook")||m.name.equals("regionalRecipe")
                ||m.name.startsWith("lambda$regionalCookbook$")||m.name.startsWith("lambda$regionalRecipe$"));
            case "kaitain" -> kaitain(actual,after);
            case "salusa-origin" -> salusaOrigin(actual);
            case "scoped" -> {
                splice(actual.fields,before.fields,after.fields,RegionalFoodRetainedMerge::key,RegionalFoodRetainedMerge::image);
                splice(actual.methods,before.methods,after.methods,RegionalFoodRetainedMerge::key,RegionalFoodRetainedMerge::image);
            }
            default -> throw new IllegalArgumentException("Unrecognised splice mode");
        }
        var nested=new HashSet<String>();
        for(var inner:actual.innerClasses)nested.add(inner.name);
        for(var inner:after.innerClasses)if(nested.add(inner.name))actual.innerClasses.add(inner);
        if(after.nestMembers!=null){
            if(actual.nestMembers==null)actual.nestMembers=new ArrayList<>();
            for(var member:after.nestMembers)if(!actual.nestMembers.contains(member))actual.nestMembers.add(member);
        }
        var writer=new ClassWriter(0);
        actual.accept(writer);
        Files.write(Path.of(args[3]),writer.toByteArray());
    }
}
