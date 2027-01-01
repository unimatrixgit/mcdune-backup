import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.*;

class WormLifeCycleCoreMerge {
    private static final String PREFIX = "com/example/dunerealms/";
    private static final String CORE = PREFIX + "DuneCore";
    private static final String MOBS = PREFIX + "SandwormMobs";
    private static final String ECOLOGY = PREFIX + "WormEcology";
    private static final String ECOLOGY_DESC = "L" + ECOLOGY + ";";
    private static final String MOBS_DESC = "L" + MOBS + ";";
    private static final String WORLD_LOCATION = "Lorg/bukkit/Location;";
    private static final String PLAYER = "Lorg/bukkit/entity/Player;";
    private static final String SNIFFER = "Lorg/bukkit/entity/Sniffer;";

    public static void main(String[] args) throws Exception {
        if (args.length == 2) {patchNaturalCap(args);return;}
        if (args.length != 3) throw new IllegalArgumentException("Expected retained, donor and output classes");
        if (args[0].equals("--check-abi")) {checkAbi(args);return;}
        var retainedReader = new ClassReader(Files.readAllBytes(Path.of(args[0])));
        ClassNode retained = parse(retainedReader);
        ClassNode donor = parse(new ClassReader(Files.readAllBytes(Path.of(args[1]))));
        if (!CORE.equals(retained.name) || !CORE.equals(donor.name)) throw new IllegalArgumentException("Wrong DuneCore class");
        addEcologyField(retained, donor);
        installEnableHook(retained);
        installDisableHook(retained);
        var isWorm = method(retained, "isWorm", "(Lorg/bukkit/entity/Entity;)Z");
        if ((isWorm.access & Opcodes.ACC_PRIVATE) == 0) throw new IllegalArgumentException("Unexpected retained isWorm access");
        isWorm.access &= ~Opcodes.ACC_PRIVATE;

        addMethod(retained, donor, "spawnSandworm", "(" + WORLD_LOCATION + PLAYER + "J)" + SNIFFER);
        addMethod(retained, donor, "generateWormSpiceField", "(" + WORLD_LOCATION + "Z)V");
        addMethod(retained, donor, "announceWormBloom", "(" + WORLD_LOCATION + ")V");
        replaceMethod(retained, donor, "onWormDeath", "(Lorg/bukkit/event/entity/EntityDeathEvent;)V");
        var harvest = method(retained, "harvestWithEvidence",
            "(Lorg/bukkit/event/block/BlockBreakEvent;Ljava/lang/Runnable;)V");
        if ((harvest.access & Opcodes.ACC_PRIVATE) == 0) throw new IllegalArgumentException("Unexpected retained harvest access");
        harvest.access &= ~Opcodes.ACC_PRIVATE;

        verifyCoreCalls(retained, donor);
        var writer = new ClassWriter(retainedReader, ClassWriter.COMPUTE_MAXS);
        retained.accept(writer);
        Files.write(Path.of(args[2]), writer.toByteArray());
    }

    private static void checkAbi(String[] args) throws Exception {
        var before = parse(new ClassReader(Files.readAllBytes(Path.of(args[1]))));
        var after = parse(new ClassReader(Files.readAllBytes(Path.of(args[2]))));
        if (!before.name.equals(after.name) || !before.superName.equals(after.superName)
                || before.access != after.access || !before.interfaces.equals(after.interfaces)) {
            throw new IllegalArgumentException("Replacement class contract differs: " + before.name);
        }
        for (var entry : before.methods) {
            if ((entry.access & Opcodes.ACC_PRIVATE) == 0) {
                var current = method(after, entry.name, entry.desc);
                if (current.access != entry.access) throw new IllegalArgumentException("Method access changed " + entry.name);
            }
        }
        for (var entry : before.fields) {
            if ((entry.access & Opcodes.ACC_PRIVATE) == 0 && after.fields.stream().noneMatch(f ->
                    f.name.equals(entry.name) && f.desc.equals(entry.desc) && f.access == entry.access)) {
                throw new IllegalArgumentException("Retained accessible field changed " + entry.name);
            }
        }
        if (after.name.equals(MOBS)) {
            method(after, "count", "()I");
            method(after, "retire", "(Ljava/util/UUID;)V");
        }
    }

    private static void patchNaturalCap(String[] args) throws Exception {
        var reader = new ClassReader(Files.readAllBytes(Path.of(args[0])));
        ClassNode hooks = parse(reader);
        if (!hooks.name.equals(PREFIX + "WormHooks")) throw new IllegalArgumentException("Wrong retained WormHooks class");
        var natural = method(hooks, "natural", "(L" + CORE + ";)V");
        var counts = new ArrayList<MethodInsnNode>();
        for (var instruction : natural.instructions) {
            if (instruction instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESTATIC
                && call.owner.equals(PREFIX + "WormBridge") && call.name.equals("count")
                && call.desc.equals("(Lorg/bukkit/plugin/java/JavaPlugin;)I")) counts.add(call);
        }
        if (counts.size() != 1) throw new IllegalArgumentException("Expected one retained worm count");
        var limit = counts.getFirst().getNext();
        if (limit.getOpcode() != Opcodes.ICONST_2 || limit.getNext().getOpcode() != Opcodes.IF_ICMPLT) {
            throw new IllegalArgumentException("Unexpected retained worm limit comparison");
        }
        natural.instructions.insertBefore(limit, new VarInsnNode(Opcodes.ALOAD, 0));
        natural.instructions.set(limit, new MethodInsnNode(Opcodes.INVOKESTATIC, ECOLOGY, "naturalCap",
            "(L" + CORE + ";)I", false));
        var writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        hooks.accept(writer);
        Files.write(Path.of(args[1]), writer.toByteArray());
    }

    private static void addEcologyField(ClassNode retained, ClassNode donor) {
        if (retained.fields.stream().anyMatch(f -> f.name.equals("wormEcology"))) {
            throw new IllegalArgumentException("Ecology field already present");
        }
        retained.fields.add(donor.fields.stream().filter(f -> f.name.equals("wormEcology") && f.desc.equals(ECOLOGY_DESC))
            .findFirst().orElseThrow(() -> new IllegalArgumentException("Donor ecology field missing")));
    }

    private static void installEnableHook(ClassNode retained) {
        var enable = method(retained, "onEnable", "()V");
        var stores = new ArrayList<FieldInsnNode>();
        for (var instruction : enable.instructions) {
            if (instruction instanceof FieldInsnNode field && field.getOpcode() == Opcodes.PUTFIELD
                    && field.owner.equals(CORE) && field.name.equals("sandwormMobs") && field.desc.equals(MOBS_DESC)) {
                stores.add(field);
            }
        }
        if (stores.size() != 1) throw new IllegalArgumentException("Expected one retained worm manager creation");
        var code = new InsnList();
        code.add(new VarInsnNode(Opcodes.ALOAD, 0));
        code.add(new TypeInsnNode(Opcodes.NEW, ECOLOGY));
        code.add(new InsnNode(Opcodes.DUP));
        code.add(new VarInsnNode(Opcodes.ALOAD, 0));
        code.add(new VarInsnNode(Opcodes.ALOAD, 0));
        code.add(new FieldInsnNode(Opcodes.GETFIELD, CORE, "sandwormMobs", MOBS_DESC));
        code.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, ECOLOGY, "<init>", "(L" + CORE + ";" + MOBS_DESC + ")V", false));
        code.add(new FieldInsnNode(Opcodes.PUTFIELD, CORE, "wormEcology", ECOLOGY_DESC));
        enable.instructions.insert(stores.getFirst(), code);
    }

    private static void installDisableHook(ClassNode retained) {
        var disable = method(retained, "onDisable", "()V");
        var code = new InsnList();
        code.add(new VarInsnNode(Opcodes.ALOAD, 0));
        code.add(new FieldInsnNode(Opcodes.GETFIELD, CORE, "wormEcology", ECOLOGY_DESC));
        code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, ECOLOGY, "closeIfPresent", "(" + ECOLOGY_DESC + ")V", false));
        disable.instructions.insert(code);
    }

    private static void verifyCoreCalls(ClassNode node, ClassNode donor) {
        for (var m : node.methods) for (var insn : m.instructions) {
            if (insn instanceof MethodInsnNode call && CORE.equals(call.owner)
                    && declared(donor, call.name, call.desc)) method(node, call.name, call.desc);
            if (insn instanceof InvokeDynamicInsnNode dynamic) for (var arg : dynamic.bsmArgs) {
                if (arg instanceof org.objectweb.asm.Handle h && CORE.equals(h.getOwner())
                        && declared(donor, h.getName(), h.getDesc())) method(node, h.getName(), h.getDesc());
            }
        }
    }

    private static boolean declared(ClassNode node, String name, String desc) {
        return node.methods.stream().anyMatch(m -> m.name.equals(name) && m.desc.equals(desc));
    }

    private static void addMethod(ClassNode retained, ClassNode donor, String name, String desc) {
        if (retained.methods.stream().anyMatch(m -> m.name.equals(name) && m.desc.equals(desc))) {
            throw new IllegalArgumentException("New method already present " + name + desc);
        }
        retained.methods.add(method(donor, name, desc));
    }

    private static void replaceMethod(ClassNode retained, ClassNode donor, String name, String desc) {
        var before = method(retained, name, desc);
        var after = method(donor, name, desc);
        if (before.access != after.access) throw new IllegalArgumentException("Unexpected method access " + name + desc);
        retained.methods.set(retained.methods.indexOf(before), after);
    }

    private static MethodNode method(ClassNode cls, String name, String desc) {
        return cls.methods.stream().filter(m -> m.name.equals(name) && m.desc.equals(desc)).findFirst()
            .orElseThrow(() -> new IllegalArgumentException("Missing exact method " + name + desc));
    }

    private static ClassNode parse(ClassReader reader) {
        var node = new ClassNode();
        reader.accept(node, 0);
        return node;
    }
}
