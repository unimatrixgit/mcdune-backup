import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.*;

class WormV2CoreMerge {
    private static final String P = "com/example/dunerealms/";
    private static final String CORE = P + "DuneCore";
    private static final String ECOLOGY = P + "WormEcology";
    private static final String THUMPER = P + "Thumper";
    private static final String MOBS = P + "SandwormMobs";
    private static final String LOCATION = "Lorg/bukkit/Location;";

    public static void main(String[] args) throws Exception {
        if (args.length != 3) throw new IllegalArgumentException("Expected retained, donor and output");
        var reader = new ClassReader(Files.readAllBytes(Path.of(args[0])));
        var retained = parse(reader);
        var donor = parse(new ClassReader(Files.readAllBytes(Path.of(args[1]))));
        require(retained.name.equals(CORE) && donor.name.equals(CORE), "Wrong Core class");
        require(retained.fields.stream().noneMatch(f -> f.name.equals("thumper")), "Thumper already integrated");
        retained.fields.add(donor.fields.stream().filter(f -> f.name.equals("thumper") && f.desc.equals("L" + THUMPER + ";"))
            .findFirst().orElseThrow());

        var enable = method(retained, "onEnable", "()V");
        var stores = new ArrayList<FieldInsnNode>();
        for (var instruction : enable.instructions)
            if (instruction instanceof FieldInsnNode field && field.getOpcode() == Opcodes.PUTFIELD
                    && field.owner.equals(CORE) && field.name.equals("wormEcology") && field.desc.equals("L" + ECOLOGY + ";")) stores.add(field);
        require(stores.size() == 1, "Expected exactly one retained ecology initialization");
        var init = new InsnList();
        init.add(new VarInsnNode(Opcodes.ALOAD, 0));
        init.add(new TypeInsnNode(Opcodes.NEW, THUMPER));
        init.add(new InsnNode(Opcodes.DUP));
        init.add(new VarInsnNode(Opcodes.ALOAD, 0));
        init.add(new VarInsnNode(Opcodes.ALOAD, 0));
        init.add(new FieldInsnNode(Opcodes.GETFIELD, CORE, "sandwormMobs", "L" + MOBS + ";"));
        init.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, THUMPER, "<init>", "(L" + CORE + ";L" + MOBS + ";)V", false));
        init.add(new FieldInsnNode(Opcodes.PUTFIELD, CORE, "thumper", "L" + THUMPER + ";"));
        enable.instructions.insert(stores.getFirst(), init);

        var disable = method(retained, "onDisable", "()V");
        var close = new InsnList();
        close.add(new VarInsnNode(Opcodes.ALOAD, 0));
        close.add(new FieldInsnNode(Opcodes.GETFIELD, CORE, "thumper", "L" + THUMPER + ";"));
        close.add(new MethodInsnNode(Opcodes.INVOKESTATIC, THUMPER, "closeIfPresent", "(L" + THUMPER + ";)V", false));
        disable.instructions.insert(close);



        install(retained, donor, false, "generateWormSpiceField", "(" + LOCATION + "ZD)V");
        install(retained, donor, true, "generateWormSpiceField", "(" + LOCATION + "Z)V");
        install(retained, donor, true, "onWormDeath", "(Lorg/bukkit/event/entity/EntityDeathEvent;)V");
        install(retained, donor, false, "factionOf", "(Ljava/util/UUID;)Ljava/lang/String;");
        var writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        retained.accept(writer);
        Files.write(Path.of(args[2]), writer.toByteArray());
    }

    private static void install(ClassNode base, ClassNode donor, boolean replace, String name, String descriptor) {
        var next = method(donor, name, descriptor);
        if (!replace) {
            require(base.methods.stream().noneMatch(m -> m.name.equals(name) && m.desc.equals(descriptor)), "Method already exists " + name);
            base.methods.add(next);
        } else {
            var old = method(base, name, descriptor);
            require(old.access == next.access, "Method access changed " + name);
            base.methods.set(base.methods.indexOf(old), next);
        }
        for (var insn : next.instructions) {
            if (insn instanceof FieldInsnNode field && field.owner.equals(CORE))
                require(base.fields.stream().anyMatch(f -> f.name.equals(field.name) && f.desc.equals(field.desc)), "Unbound Core field " + field.name);
            if (insn instanceof MethodInsnNode call && call.owner.equals(CORE)) method(base, call.name, call.desc);
        }
    }

    private static MethodNode method(ClassNode cls, String name, String descriptor) {
        return cls.methods.stream().filter(m -> m.name.equals(name) && m.desc.equals(descriptor)).findFirst()
            .orElseThrow(() -> new IllegalArgumentException("Missing " + name + descriptor));
    }

    private static ClassNode parse(ClassReader reader) {
        var node = new ClassNode();
        reader.accept(node, 0);
        return node;
    }

    private static void require(boolean valid, String message) {
        if (!valid) throw new IllegalArgumentException(message);
    }
}
