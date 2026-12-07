import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;

import java.util.List;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;
import org.objectweb.asm.tree.*;

class SalusaRetainedMerge {
    private static final String CORE = "com/example/dunerealms/";
    private static final String TERRAIN = "com/example/duneterrain/";
    private static final String JARVIS = "com/dunerealms/jarvis/ExchangeInventory";
    private static final String CONTROLLER = CORE + "SalusaV2SalusaWorms";
    private static final String PLUGIN = "Lorg/bukkit/plugin/Plugin;";
    private static final String PLAYER = "Lorg/bukkit/entity/Player;";
    private static final String STACK = "Lorg/bukkit/inventory/ItemStack;";
    private static final String STRING = "Ljava/lang/String;";
    private static final List<String> FAMILIES = List.of("SalusaWorms", "WormWorldProfile", "SandwormMobs",
        "SandwormModel", "WormHitboxes", "WormEcology", "WormLifeCycle", "WormTransport", "WormMakerModels",
        "MakerSkin", "MakerEcologyActions", "WormHabitat", "WormBloomPlacement", "Thumper");

    public static void main(String[] args) throws Exception {
        if (args.length != 4) throw new IllegalArgumentException("Expected mode, baseline, donor and output");
        String mode = args[0];
        var reader = new ClassReader(Files.readAllBytes(Path.of(args[1])));
        var writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        if (mode.equals("relocate")) {
            reader.accept(new ClassRemapper(writer, new Remapper(Opcodes.ASM9) {
                @Override public String map(String name) {
                    if (!name.startsWith(CORE)) return name;
                    String path = name.substring(CORE.length());
                    String family = path.split("\\$", 2)[0];
                    return FAMILIES.contains(family) ? CORE + "SalusaV2" + path : name;
                }
            }), 0);
        } else {
            ClassNode target = parse(reader);
            switch (mode) {
                case "core" -> core(target);
                case "terrain" -> terrain(target);
                case "hydration" -> alias(target,CORE + "HydrationProfiles","realm","salusa_secundus");
                case "origin" -> alias(target,"com/dunerealms/jarvis/ItemOrigin","label","Salusa Secundus");
                case "jarvis" -> jarvis(target, parse(new ClassReader(Files.readAllBytes(Path.of(args[2])))));
                default -> throw new IllegalArgumentException("Unexpected Salusa graft mode");
            }
            target.accept(writer);
        }
        Files.write(Path.of(args[3]), writer.toByteArray());
    }

    private static void core(ClassNode target) {
        require(target.name.equals(CORE + "DuneCore"), "Wrong retained Core");
        MethodNode enable = method(target, "onEnable", "()V");
        var stores = new ArrayList<FieldInsnNode>();
        for (var instruction : enable.instructions)
            if (instruction instanceof FieldInsnNode field && field.getOpcode() == Opcodes.PUTFIELD
                && field.owner.equals(target.name) && field.name.equals("sandwormMobs")
                && field.desc.equals("L" + CORE + "SandwormMobs;")) stores.add(field);
        require(stores.size() == 1, "Expected only one existing worm manager initializer");
        enable.instructions.insert(stores.getFirst(), staticCall(CONTROLLER, "startIfKaitain", "(L" + target.name + ";)V"));
        method(target, "onDisable", "()V").instructions.insert(staticCall(CONTROLLER, "stop", "(L" + target.name + ";)V"));
    }

    private static void terrain(ClassNode target) {
        require(target.name.equals(TERRAIN + "DuneTerrain"), "Wrong retained Terrain");
        MethodNode enable = method(target, "onEnable", "()V");
        enable.instructions.insert(staticCall(TERRAIN + "SalusaTerrain", "start", "(" + PLUGIN + ")V"));
        installGenerator(target, "getDefaultWorldGenerator", "Lorg/bukkit/generator/ChunkGenerator;", true);
        installGenerator(target, "getDefaultBiomeProvider", "Lorg/bukkit/generator/BiomeProvider;", false);
    }

    private static void installGenerator(ClassNode owner, String name, String result, boolean newGenerator) {
        var retained = method(owner, name, "(" + STRING + STRING + ")" + result);
        var code = new InsnList();
        var original = new LabelNode();
        String type = TERRAIN + "SalusaTerrain";
        code.add(new VarInsnNode(Opcodes.ALOAD, 1));
        code.add(new VarInsnNode(Opcodes.ALOAD, 2));
        code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, type, "requested", "(" + STRING + STRING + ")Z", false));
        code.add(new JumpInsnNode(Opcodes.IFEQ, original));
        if (newGenerator) {
            code.add(new TypeInsnNode(Opcodes.NEW, type));
            code.add(new InsnNode(Opcodes.DUP));
            code.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, type, "<init>", "()V", false));
        } else code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, type, "provider", "()" + result, false));
        code.add(new InsnNode(Opcodes.ARETURN));
        code.add(original);
        code.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        retained.instructions.insert(code);
    }

    private static void alias(ClassNode owner, String className, String methodName, String output) {
        require(owner.name.equals(className), "Wrong retained alias class");
        MethodNode target = method(owner, methodName, "(" + STRING + ")" + STRING);
        var code = new InsnList();
        var original = new LabelNode();
        code.add(new LdcInsnNode("salusa_secundus"));
        code.add(new VarInsnNode(Opcodes.ALOAD, 0));
        code.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/lang/String", "equals", "(Ljava/lang/Object;)Z", false));
        code.add(new JumpInsnNode(Opcodes.IFEQ, original));
        code.add(new LdcInsnNode(output));
        code.add(new InsnNode(Opcodes.ARETURN));
        code.add(original);
        code.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        target.instructions.insert(code);
    }

    private static void jarvis(ClassNode base, ClassNode donor) {
        require(base.name.equals(JARVIS) && donor.name.equals(JARVIS), "Wrong retained exchange inventory");
        copy(base, donor, "lightSpice", "(" + STACK + ")Z", false);
        copy(base, donor, "lightWorld", "(" + PLAYER + ")Z", false);
        copy(base, donor, "saleSpice", "(" + STACK + STRING + ")Z", true);
        copy(base, donor, "spiceUnits", "(" + STACK + STRING + ")I", true);
        copy(base, donor, "spiceCount", "(" + PLAYER + STRING + ")I", true);
        copy(base, donor, "sellSpice", "(" + PLAYER + "Lcom/google/gson/JsonObject;)V", true);

        String before = "SELECT id FROM dune_exchange_inventory_ops WHERE actor_uuid=? AND kind IN ('spice-guild','spice-smuggler') ORDER BY created_at DESC LIMIT 64";
        String after = before.replace("'spice-smuggler'", "'spice-smuggler','spice-light'");
        var anchors = new ArrayList<LdcInsnNode>();
        for (MethodNode method : base.methods) for (var instruction : method.instructions)
            if (instruction instanceof LdcInsnNode literal && before.equals(literal.cst)) anchors.add(literal);
        require(anchors.size() == 1, "Existing spice receipt query changed");
        anchors.getFirst().cst = after;
    }

    private static void copy(ClassNode base, ClassNode donor, String name, String desc, boolean replace) {
        MethodNode after = method(donor, name, desc);
        if (!replace) {
            require(base.methods.stream().noneMatch(m -> m.name.equals(name) && m.desc.equals(desc)), "Existing method " + name);
            base.methods.add(after);
        } else {
            MethodNode before = method(base, name, desc);
            require(before.access == after.access, "Method accessibility changed: " + name);
            base.methods.set(base.methods.indexOf(before), after);
        }
        for (var instruction : after.instructions) {
            if (instruction instanceof FieldInsnNode f && f.owner.equals(base.name))
                require(base.fields.stream().anyMatch(x -> x.name.equals(f.name) && x.desc.equals(f.desc)), "Unbound field " + f.name);
            if (instruction instanceof MethodInsnNode m && m.owner.equals(base.name)) method(base, m.name, m.desc);
            if (instruction instanceof InvokeDynamicInsnNode dynamic) for (var argument : dynamic.bsmArgs)
                if (argument instanceof org.objectweb.asm.Handle h && h.getOwner().equals(base.name)) method(base, h.getName(), h.getDesc());
        }
    }

    private static InsnList staticCall(String owner, String name, String descriptor) {
        var code = new InsnList();
        code.add(new VarInsnNode(Opcodes.ALOAD, 0));
        code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, owner, name, descriptor, false));
        return code;
    }

    private static MethodNode method(ClassNode cls, String name, String descriptor) {
        return cls.methods.stream().filter(m -> m.name.equals(name) && m.desc.equals(descriptor)).findFirst()
            .orElseThrow(() -> new IllegalArgumentException("Missing exact method " + name + descriptor));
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
