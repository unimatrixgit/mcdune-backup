import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.*;

final class BuilderProfileCoreOverlay implements Opcodes {
    private static final String DB = "com/example/dunerealms/SharedDatabase";
    private static final String CORE = "com/example/dunerealms/DuneCore";
    private static final String PLAYER = "Lorg/bukkit/entity/Player;";
    private static final String MAP = "Ljava/util/Map;";
    private static final String CONNECTION = "Ljava/sql/Connection;";
    private static final String GUARD = "(" + PLAYER + CONNECTION + "Z)Z";
    private static final String LEASE = DB + "$BuilderLease";

    public static void main(String[] args) throws Exception {
        if (args.length != 5) throw new IllegalArgumentException("Expected retained DB/Core, donor DB/Core and output directory");
        var retainedBytes = Files.readAllBytes(Path.of(args[0]));
        var coreBytes = Files.readAllBytes(Path.of(args[1]));
        var retained = read(retainedBytes, DB);
        var core = read(coreBytes, CORE);
        var donor = read(Files.readAllBytes(Path.of(args[2])), DB);
        var donorCore = read(Files.readAllBytes(Path.of(args[3])), CORE);
        var field = donor.fields.stream().filter(f -> f.name.equals("builderLeases") && f.desc.equals(MAP)).findFirst().orElseThrow();
        if (retained.fields.stream().anyMatch(f -> f.name.equals(field.name))) throw new IllegalArgumentException("Builder leases already exist");
        retained.fields.add(field);
        if (retained.nestMembers == null) retained.nestMembers = new ArrayList<>();
        retained.nestMembers.add(LEASE);
        retained.innerClasses.add(donor.innerClasses.stream().filter(c -> c.name.equals(LEASE)).findFirst().orElseThrow());

        var constructor = method(retained, "<init>", "(Lorg/bukkit/plugin/java/JavaPlugin;)V");
        var init = new InsnList();
        init.add(new VarInsnNode(ALOAD, 0));
        init.add(new TypeInsnNode(NEW, "java/util/HashMap"));
        init.add(new InsnNode(DUP));
        init.add(new MethodInsnNode(INVOKESPECIAL, "java/util/HashMap", "<init>", "()V", false));
        init.add(new FieldInsnNode(PUTFIELD, DB, field.name, MAP));
        var parent = constructor.instructions.iterator();
        while (parent.hasNext()) {
            var next = parent.next();
            if (next instanceof MethodInsnNode call && call.getOpcode() == INVOKESPECIAL
                    && call.owner.equals("java/lang/Object") && call.name.equals("<init>")) {
                constructor.instructions.insert(next, init);
                break;
            }
        }
        if (init.size() != 0) throw new IllegalArgumentException("Missing retained superclass constructor");
        constructor.maxStack = Math.max(constructor.maxStack, 3);

        for (String name : List.of("freezeBuilderProfile", "thawBuilderProfile", "bindBuilderUuid",
                "preserveFrozenBuilderProfile", "requireUnfrozenBuilderProfile", "forgetBuilderProfile")) {
            var matches = donor.methods.stream().filter(m -> m.name.equals(name)).toList();
            if (matches.size() != 1 || retained.methods.stream().anyMatch(m -> m.name.equals(name)))
                throw new IllegalArgumentException("Unexpected donor or retained method " + name);
            retained.methods.add(matches.getFirst());
        }

        var write = method(retained, "writePlayer", "(" + PLAYER + MAP + "Z)V");
        var writePrefix = new InsnList();
        writePrefix.add(new VarInsnNode(ALOAD, 0));
        writePrefix.add(new VarInsnNode(ALOAD, 1));
        writePrefix.add(new VarInsnNode(ALOAD, 0));
        writePrefix.add(new FieldInsnNode(GETFIELD, DB, "sessions", MAP));
        uuid(writePrefix);
        writePrefix.add(new MethodInsnNode(INVOKEINTERFACE, "java/util/Map", "get", "(Ljava/lang/Object;)Ljava/lang/Object;", true));
        writePrefix.add(new TypeInsnNode(CHECKCAST, "java/sql/Connection"));
        writePrefix.add(new VarInsnNode(ILOAD, 3));
        writePrefix.add(new MethodInsnNode(INVOKEVIRTUAL, DB, "preserveFrozenBuilderProfile", GUARD, false));
        var old = new LabelNode();
        writePrefix.add(new JumpInsnNode(IFEQ, old));
        writePrefix.add(new InsnNode(RETURN));
        writePrefix.add(old);
        writePrefix.add(new FrameNode(F_SAME, 0, null, 0, null));
        write.instructions.insert(writePrefix);
        write.maxStack = Math.max(write.maxStack, 4);

        var transaction = method(retained, "transaction", "(" + PLAYER + MAP + "Ljava/util/function/Consumer;)V");
        transaction.instructions.insert(callPlayer("requireUnfrozenBuilderProfile"));
        transaction.maxStack = Math.max(transaction.maxStack, 2);

        var release = method(retained, "releasePlayer", "(" + PLAYER + MAP + ")V");
        int cleanupSites = 0;
        for (var instruction : release.instructions.toArray()) {
            if (instruction instanceof FieldInsnNode access && access.getOpcode() == GETFIELD
                    && access.owner.equals(DB) && access.name.equals("sessions")) {
                var receiver = access.getPrevious();
                if (!(receiver instanceof VarInsnNode load) || load.getOpcode() != ALOAD || load.var != 0)
                    throw new IllegalArgumentException("Unexpected release cleanup boundary");
                release.instructions.insertBefore(receiver, callPlayer("forgetBuilderProfile"));
                cleanupSites++;
            }
        }
        if (cleanupSites != 2) throw new IllegalArgumentException("Expected normal and exceptional release cleanup");
        release.maxStack = Math.max(release.maxStack, 2);

        var close = method(retained, "close", "()V");
        var reset = new InsnList();
        reset.add(new VarInsnNode(ALOAD, 0));
        reset.add(new FieldInsnNode(GETFIELD, DB, field.name, MAP));
        reset.add(new MethodInsnNode(INVOKEINTERFACE, "java/util/Map", "clear", "()V", true));
        close.instructions.insert(reset);
        close.maxStack = Math.max(close.maxStack, 1);

        core.methods.add(method(donorCore, "freezeBuilderProfile", "(" + PLAYER + ")Ljava/util/UUID;"));
        write(retainedBytes, retained, Path.of(args[4], "SharedDatabase.class"));
        write(coreBytes, core, Path.of(args[4], "DuneCore.class"));
    }

    private static void uuid(InsnList code) {
        code.add(new VarInsnNode(ALOAD, 1));
        code.add(new MethodInsnNode(INVOKEINTERFACE, "org/bukkit/entity/Player", "getUniqueId", "()Ljava/util/UUID;", true));
    }

    private static InsnList callPlayer(String name) {
        var code = new InsnList();
        code.add(new VarInsnNode(ALOAD, 0));
        code.add(new VarInsnNode(ALOAD, 1));
        code.add(new MethodInsnNode(INVOKEVIRTUAL, DB, name, "(" + PLAYER + ")V", false));
        return code;
    }

    private static ClassNode read(byte[] bytes, String name) {
        var node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        if (!node.name.equals(name)) throw new IllegalArgumentException("Unexpected class: " + node.name);
        return node;
    }

    private static MethodNode method(ClassNode node, String name, String descriptor) {
        return node.methods.stream().filter(m -> m.name.equals(name) && m.desc.equals(descriptor)).findFirst().orElseThrow();
    }

    private static void write(byte[] original, ClassNode modified, Path output) throws Exception {
        var writer = new ClassWriter(new ClassReader(original), 0);
        modified.accept(writer);
        Files.write(output, writer.toByteArray());
    }
}
