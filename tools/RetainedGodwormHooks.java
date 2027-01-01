import java.nio.file.*;
import java.util.*;
import java.util.function.Predicate;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

public final class RetainedGodwormHooks {
    private static final String PKG="com/example/dunerealms/";
    private static final String CORE=PKG+"DuneCore";
    private static final String ECOLOGY=PKG+"WormEcology";
    private static final String EQUIPMENT=PKG+"GodwormEquipment";
    private static final String TRAIL=PKG+"GodwormSpiceTrail";

    public static void main(String[] args) throws Exception {
        byte[] raw=Files.readAllBytes(Path.of(args[0]));
        var node=new ClassNode();
        var reader=new ClassReader(raw);
        reader.accept(node,0);
        if (node.name.equals(PKG+"WormHooks") && args[2].equals("arrakis")) {
            filterPlayers(method(node,"natural","(L"+CORE+";)V"));
            write(reader,node,args[1]);
            return;
        }
        if (ECOLOGY.equals(node.name) && args[2].equals("arrakis")) {
            patchEcology(node);
            write(reader,node,args[1]);
            return;
        }
        if (!CORE.equals(node.name)) throw new IllegalStateException("Unexpected retained Godworm adapter target");
        boolean arrakis=args[2].equals("arrakis");
        var enable=method(node,"onEnable","()V");
        if (find(enable,i -> call(i,EQUIPMENT,"start")).size()!=0) throw new IllegalStateException("Already patched");
        var homes=find(enable,i -> i instanceof FieldInsnNode f && f.getOpcode()==Opcodes.PUTFIELD
            && f.owner.equals(CORE) && f.desc.equals("L"+ECOLOGY+";"));
        if (arrakis && homes.size()!=1) throw new IllegalStateException("Expected one Arrakis ecology assignment");
        var hydration=find(enable,i -> call(i,PKG+"HydrationProfiles","start"));
        if (hydration.size()!=3) throw new IllegalStateException("Unexpected retained enable structure");
        enable.instructions.insert(hydration.getLast(),startEquipment());
        if (arrakis) {
            var trail=new InsnList();
            trail.add(new TypeInsnNode(Opcodes.NEW,TRAIL));
            trail.add(new InsnNode(Opcodes.DUP));
            trail.add(new VarInsnNode(Opcodes.ALOAD,0));
            trail.add(new VarInsnNode(Opcodes.ALOAD,0));
            var field=(FieldInsnNode)homes.getFirst();
            trail.add(new FieldInsnNode(Opcodes.GETFIELD,field.owner,field.name,field.desc));
            trail.add(new MethodInsnNode(Opcodes.INVOKESPECIAL,TRAIL,"<init>","(L"+CORE+";L"+ECOLOGY+";)V",false));
            trail.add(new InsnNode(Opcodes.POP));
            enable.instructions.insert(field,trail);

            var death=method(node,"onWormDeath","(Lorg/bukkit/event/entity/EntityDeathEvent;)V");
            var conversions=find(death,i -> i instanceof LdcInsnNode constant && "tame_conversion".equals(constant.cst));
            if (conversions.size()!=1) throw new IllegalStateException("Tame conversion guard ambiguous");
            var cursor=conversions.getFirst();
            for (;cursor!=null && cursor.getOpcode()!=Opcodes.RETURN;cursor=cursor.getNext()) {}
            if (cursor==null) throw new IllegalStateException("Tame conversion early return missing");
            var branch=cursor.getPrevious();
            while(branch!=null && branch.getOpcode()<0) branch=branch.getPrevious();
            if (!(branch instanceof JumpInsnNode jump) || jump.getOpcode()!=Opcodes.IFEQ
                || !find(death,i -> call(i,CORE,"generateWormSpiceField")).contains(nextCall(jump.label,CORE,"generateWormSpiceField")))
                throw new IllegalStateException("Unexpected worm death structure");
            var reward=new InsnList();
            reward.add(new VarInsnNode(Opcodes.ALOAD,1));
            reward.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL,"org/bukkit/event/entity/EntityDeathEvent","getDrops","()Ljava/util/List;",false));
            reward.add(new InsnNode(Opcodes.ICONST_4));
            reward.add(new MethodInsnNode(Opcodes.INVOKESTATIC,EQUIPMENT,"scutes","(I)Lorg/bukkit/inventory/ItemStack;",false));
            reward.add(new MethodInsnNode(Opcodes.INVOKEINTERFACE,"java/util/List","add","(Ljava/lang/Object;)Z",true));
            reward.add(new InsnNode(Opcodes.POP));
            var ordinary=jump.label.getNext();
            while(ordinary.getOpcode()<0) ordinary=ordinary.getNext();
            death.instructions.insertBefore(ordinary,reward);
        }
        method(node,"onDisable","()V").instructions.insert(
            new MethodInsnNode(Opcodes.INVOKESTATIC,EQUIPMENT,"stop","()V",false));
        write(reader,node,args[1]);
    }
    private static void patchEcology(ClassNode ecology){
        filterPlayers(method(ecology,"hatch","(Lorg/bukkit/Location;J)Z"));
        var feel=method(ecology,"feel","(Lorg/bukkit/entity/Player;I)V");
        if (ecology.fields.stream().noneMatch(f -> f.name.equals("meters") && f.desc.equals("Ljava/util/Map;")))
            throw new IllegalStateException("Vibration meter field missing");
        var clear=new InsnList();
        clear.add(new VarInsnNode(Opcodes.ALOAD,0));
        clear.add(new FieldInsnNode(Opcodes.GETFIELD,ECOLOGY,"meters","Ljava/util/Map;"));
        clear.add(new VarInsnNode(Opcodes.ALOAD,1));
        clear.add(new MethodInsnNode(Opcodes.INVOKEINTERFACE,"org/bukkit/entity/Player","getUniqueId","()Ljava/util/UUID;",true));
        clear.add(new MethodInsnNode(Opcodes.INVOKEINTERFACE,"java/util/Map","remove","(Ljava/lang/Object;)Ljava/lang/Object;",true));
        clear.add(new InsnNode(Opcodes.POP));
        feel.instructions.insertBefore(firstExecutable(feel.instructions.getFirst()),guard(1,clear));

        var callbacks=ecology.methods.stream().filter(m -> m.name.startsWith("lambda$summon$")
            && m.desc.equals("(Ljava/util/UUID;Lorg/bukkit/entity/Player;Lorg/bukkit/World;)V")).toList();
        if (callbacks.size()!=1) throw new IllegalStateException("Unexpected delayed vibration callbacks");
        var delayed=callbacks.getFirst();
        var random=find(delayed,i -> call(i,"java/util/concurrent/ThreadLocalRandom","current"));
        var cleanup=find(delayed,i -> call(i,"java/util/Set","remove"));
        if (random.size()!=1 || cleanup.size()!=1 || delayed.instructions.indexOf(cleanup.getFirst())>=delayed.instructions.indexOf(random.getFirst()))
            throw new IllegalStateException("Delayed vibration cleanup must run before the armour check");
        delayed.instructions.insertBefore(random.getFirst(),guard(2,new InsnList()));

        var maker=method(ecology,"markMakersSpice","(Lorg/bukkit/block/Block;)V");
        var placements=find(maker,i -> call(i,PKG+"MachineDepositGeneration","placeRetained"));
        if (placements.size()!=1) throw new IllegalStateException("Unexpected retained spice placement count");
        var placement=(MethodInsnNode)placements.getFirst();
        if (!placement.desc.equals("(Lorg/bukkit/block/Block;Lorg/bukkit/Material;)V"))
            throw new IllegalStateException("Unexpected retained spice placement signature");
        placement.name="place";
        placement.desc="(Lorg/bukkit/block/Block;Lorg/bukkit/Material;)Z";
        var ok=new LabelNode();
        var placementResult=new InsnList();
        placementResult.add(new JumpInsnNode(Opcodes.IFNE,ok));
        placementResult.add(new InsnNode(Opcodes.RETURN));
        placementResult.add(ok);
        placementResult.add(new FrameNode(Opcodes.F_SAME,0,null,0,null));
        maker.instructions.insert(placement,placementResult);
    }
    private static AbstractInsnNode firstExecutable(AbstractInsnNode node){
        for(var cursor=node;cursor!=null;cursor=cursor.getNext()) if(cursor.getOpcode()>=0) return cursor;
        throw new IllegalStateException("Expected executable method");
    }
    private static InsnList guard(int player,InsnList onWearing){
        var proceed=new LabelNode();
        var code=new InsnList();
        code.add(new VarInsnNode(Opcodes.ALOAD,player));
        code.add(new MethodInsnNode(Opcodes.INVOKESTATIC,EQUIPMENT,"wearing","(Lorg/bukkit/entity/Player;)Z",false));
        code.add(new JumpInsnNode(Opcodes.IFEQ,proceed));
        code.add(onWearing);
        code.add(new InsnNode(Opcodes.RETURN));
        code.add(proceed);
        code.add(new FrameNode(Opcodes.F_SAME,0,null,0,null));
        return code;
    }
    private static void filterPlayers(MethodNode method){
        var queries=find(method,i -> call(i,"org/bukkit/World","getPlayers"));
        if (queries.size()!=1) throw new IllegalStateException("Expected a single natural worm target pool");
        method.instructions.insert(queries.getFirst(),new MethodInsnNode(Opcodes.INVOKESTATIC,EQUIPMENT,"wormTargets",
            "(Ljava/util/List;)Ljava/util/List;",false));
    }
    private static void write(ClassReader reader, ClassNode node, String output) throws Exception {
        var writer=new ClassWriter(reader,ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        Files.write(Path.of(output),writer.toByteArray());
    }
    private static InsnList startEquipment(){
        var list=new InsnList();
        list.add(new VarInsnNode(Opcodes.ALOAD,0));
        list.add(new MethodInsnNode(Opcodes.INVOKESTATIC,EQUIPMENT,"start","(Lorg/bukkit/plugin/Plugin;)V",false));
        return list;
    }
    private static AbstractInsnNode nextCall(AbstractInsnNode first,String owner,String name){
        for(var i=first;i!=null && i.getOpcode()!=Opcodes.RETURN;i=i.getNext()) if(call(i,owner,name))return i;
        throw new IllegalStateException("Missing call "+name);
    }
    private static boolean call(AbstractInsnNode i,String owner,String name){
        return i instanceof MethodInsnNode m && m.owner.equals(owner) && m.name.equals(name);
    }
    private static List<AbstractInsnNode> find(MethodNode m,Predicate<AbstractInsnNode> predicate){
        return Arrays.stream(m.instructions.toArray()).filter(predicate).toList();
    }
    private static MethodNode method(ClassNode n,String name,String desc){
        return n.methods.stream().filter(m->m.name.equals(name)&&m.desc.equals(desc)).findFirst().orElseThrow();
    }
}
