import java.nio.file.*;
import java.util.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

public final class CreakingRetainedMerge {
    static final String TERRAIN = "com/example/duneterrain/TemperateLandscape";
    static final String HELPER = "com/example/duneterrain/RetainedCreakingTree";
    static final String CHUNK = "org/bukkit/generator/ChunkGenerator$ChunkData";
    static final String GEN_DESC = "(Lorg/bukkit/generator/WorldInfo;Ljava/util/Random;IIL"+CHUNK+";Ljava/lang/String;)V";
    static final String HOOK_DESC = "(L"+CHUNK+";IIIJIILorg/bukkit/block/Biome;Lorg/bukkit/Material;)V";
    record Pattern(int opcode, int var) {}
    static Pattern pattern(int opcode,int var){return new Pattern(opcode,var);}
    static AbstractInsnNode prior(AbstractInsnNode insn) {
        var next=insn.getPrevious();
        while(next != null && next.getOpcode()<0) next=next.getPrevious();
        return next;
    }
    static AbstractInsnNode next(AbstractInsnNode insn) {
        var next=insn.getNext();
        while(next != null && next.getOpcode()<0) next=next.getNext();
        return next;
    }
    static boolean identity(AbstractInsnNode insn,int opcode,int var) {
        return insn != null && insn.getOpcode()==opcode && (var<0 || insn instanceof VarInsnNode v && v.var==var);
    }
    static boolean matches(MethodInsnNode set) {
        var probe=prior(set);
        for(var p:List.of(pattern(Opcodes.ALOAD,21),pattern(Opcodes.ILOAD,14),pattern(Opcodes.IADD,-1),
            pattern(Opcodes.ILOAD,24),pattern(Opcodes.ILOAD,15),pattern(Opcodes.ILOAD,13),pattern(Opcodes.ALOAD,4))){
            if (!identity(probe,p.opcode,p.var)) return false;
            probe=prior(probe);
        }
        var bump=next(set);
        if (!(bump instanceof IincInsnNode incr) || incr.var != 24 || incr.incr != 1) return false;
        if (!(next(bump) instanceof JumpInsnNode back) || back.getOpcode()!=Opcodes.GOTO) return false;
        var gate=next(back.label);
        return identity(gate,Opcodes.ILOAD,24)&&identity(next(gate),Opcodes.ILOAD,23)
            && next(next(gate)) instanceof JumpInsnNode exit && exit.getOpcode()==Opcodes.IF_ICMPGT
            && identity(next(exit.label),Opcodes.ALOAD,21);
    }
    public static void main(String[] args) throws Exception {
        if (args.length==3) {
            addExistingMobDependency(Path.of(args[0]),Path.of(args[1]),Path.of(args[2]));
            return;
        }
        byte[] raw=Files.readAllBytes(Path.of(args[0]));
        var reader=new ClassReader(raw);
        var node=new ClassNode();
        reader.accept(node,0);
        if (!node.name.equals(TERRAIN)) throw new IllegalStateException("Unexpected retained class");
        var method=node.methods.stream().filter(m->m.name.equals("generate") && m.desc.equals(GEN_DESC)).findFirst().orElseThrow();
        var anchors=new ArrayList<MethodInsnNode>();
        for(var insn:method.instructions.toArray()) if(insn instanceof MethodInsnNode call && call.owner.equals(CHUNK)
            && call.name.equals("setBlock") && call.desc.equals("(IIILorg/bukkit/Material;)V") && matches(call)) anchors.add(call);
        if(anchors.size()!=1) throw new IllegalStateException("Expected one exact trunk-loop anchor; found "+anchors.size());
        var back=(JumpInsnNode)next(next(anchors.getFirst()));
        var gate=next(back.label);
        var exit=(JumpInsnNode)next(next(gate));
        var hook=new InsnList();
        for(var p:List.of(pattern(Opcodes.ALOAD,4),pattern(Opcodes.ILOAD,13),pattern(Opcodes.ILOAD,15),
            pattern(Opcodes.ILOAD,14),pattern(Opcodes.LLOAD,10),pattern(Opcodes.ILOAD,16),pattern(Opcodes.ILOAD,17),
            pattern(Opcodes.ALOAD,20),pattern(Opcodes.ALOAD,21))) hook.add(new VarInsnNode(p.opcode,p.var));
        hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC,HELPER,"place",HOOK_DESC,false));
        method.instructions.insertBefore(next(exit.label),hook);
        var writer=new ClassWriter(reader,ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        Files.write(Path.of(args[1]),writer.toByteArray());
    }
    private static void addExistingMobDependency(Path scoped, Path donor, Path result) throws Exception {
        String owner="com/example/duneterrain/PlanetMobs";
        String desc="(Ljava/lang/String;Ljava/lang/String;)Z";
        var retained=new ClassNode();
        var reader=new ClassReader(Files.readAllBytes(scoped));
        reader.accept(retained,0);
        var source=new ClassNode();
        new ClassReader(Files.readAllBytes(donor)).accept(source,0);
        if (!retained.name.equals(owner)||!source.name.equals(owner)) throw new IllegalStateException("Unexpected mob class name");
        var predicate=(java.util.function.Predicate<MethodNode>)m->m.name.equals("allowedColdPig")&&m.desc.equals(desc);
        if(retained.methods.stream().anyMatch(predicate)) throw new IllegalStateException("Mob helper already exists");
        long calls=retained.methods.stream().filter(m->m.name.equals("allowed")&&m.desc.equals("(Ljava/lang/String;Ljava/lang/String;Z)Z"))
            .flatMap(m->Arrays.stream(m.instructions.toArray())).filter(i->i instanceof MethodInsnNode c
                && c.getOpcode()==Opcodes.INVOKESTATIC&&c.owner.equals(owner)&&c.name.equals("allowedColdPig")&&c.desc.equals(desc)).count();
        if(calls!=1) throw new IllegalStateException("Expected a single retained missing-helper call");
        var helper=source.methods.stream().filter(predicate).findFirst().orElseThrow();
        if((helper.access&(Opcodes.ACC_PRIVATE|Opcodes.ACC_STATIC))!=(Opcodes.ACC_PRIVATE|Opcodes.ACC_STATIC)
            ||Arrays.stream(helper.instructions.toArray()).filter(i->i instanceof MethodInsnNode)
                .map(i->(MethodInsnNode)i).anyMatch(i->!i.owner.equals("java/lang/String")||!i.name.equals("equals")))
            throw new IllegalStateException("Unexpected mob helper dependencies");
        retained.methods.add(helper);
        var writer=new ClassWriter(reader,0);
        retained.accept(writer);
        Files.write(result,writer.toByteArray());
    }
}
