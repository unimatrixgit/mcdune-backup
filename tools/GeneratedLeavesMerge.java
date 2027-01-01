import java.nio.file.Files;
import java.nio.file.Path;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

class GeneratedLeavesMerge {
    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Expected retained class and output");
        byte[] bytes = Files.readAllBytes(Path.of(args[0]));
        var reader = new ClassReader(bytes);
        var terrain = new ClassNode();
        reader.accept(terrain,0);
        if (!terrain.name.equals("com/example/duneterrain/TemperateLandscape"))
            throw new IllegalArgumentException("Unexpected terrain class");
        var generator = terrain.methods.stream().filter(m -> m.name.equals("generate") && m.desc.equals(
            "(Lorg/bukkit/generator/WorldInfo;Ljava/util/Random;IILorg/bukkit/generator/ChunkGenerator$ChunkData;Ljava/lang/String;)V"))
            .findFirst().orElseThrow();
        AbstractInsnNode persistent = null;
        for (var instruction : generator.instructions) {
            if (!(instruction instanceof MethodInsnNode call)
                || !call.owner.equals("org/bukkit/block/data/type/Leaves")
                || !call.name.equals("setPersistent") || !call.desc.equals("(Z)V")) continue;
            var argument = call.getPrevious();
            while (argument != null && argument.getOpcode() < 0) argument = argument.getPrevious();
            if (persistent != null || argument==null || argument.getOpcode()!=Opcodes.ICONST_1)
                throw new IllegalArgumentException("Unexpected generated leaf persistence setter");
            persistent = argument;
        }
        if (persistent == null) throw new IllegalArgumentException("Retained persistent foliage marker absent");
        char[] scratch = new char[reader.getMaxStringLength()];
        int reference = 0;
        for (int i=1;i<reader.getItemCount();i++) {
            int entry = reader.getItem(i);
            if (entry==0 || reader.readByte(entry-1)!=11
                || !"org/bukkit/block/data/type/Leaves".equals(reader.readClass(entry,scratch))) continue;
            int target = reader.getItem(reader.readUnsignedShort(entry+2));
            if (!"setPersistent".equals(reader.readUTF8(target,scratch))
                || !"(Z)V".equals(reader.readUTF8(target+2,scratch))) continue;
            if (reference!=0) throw new IllegalArgumentException("Ambiguous interface reference");
            reference=i;
        }
        if (reference==0) throw new IllegalArgumentException("Leaf interface reference absent");
        int offset=-1;
        for (int i=reader.header;i+5<bytes.length;i++) {
            if ((bytes[i]&255)!=Opcodes.ICONST_1 || (bytes[i+1]&255)!=Opcodes.INVOKEINTERFACE
                || reader.readUnsignedShort(i+2)!=reference || bytes[i+4]!=2 || bytes[i+5]!=0) continue;
            if (offset!=-1) throw new IllegalArgumentException("Ambiguous persistence bytecode");
            offset=i;
        }
        if (offset==-1) throw new IllegalArgumentException("Missing persistence bytecode");
        bytes[offset]=(byte)Opcodes.ICONST_0;
        Files.write(Path.of(args[1]),bytes);
    }
}
