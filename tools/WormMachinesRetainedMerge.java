import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.SimpleRemapper;
import org.objectweb.asm.tree.*;

public final class WormMachinesRetainedMerge implements Opcodes {
    private static final String P = "com/example/dunerealms/";
    private static final String CORE = P + "DuneCore";
    private static final String BLOCK = "org/bukkit/block/Block";
    private static final String BLOCK_ARG = "(L" + BLOCK + ";)";
    private static final String BREAK = "(Lorg/bukkit/event/block/BlockBreakEvent;)V";
    private static final String CMD = "(Lorg/bukkit/command/CommandSender;Lorg/bukkit/command/Command;Ljava/lang/String;[Ljava/lang/String;)Z";
    private static final String CORE_ARG = "(L" + CORE + ";)";
    private static final String PROVIDER = "(L" + CORE + ";L" + BLOCK + ";)Z";
    private static final Set<String> ADDITIONS = Set.of("isArrakisMachineBloom" + BLOCK_ARG + "Z", "machineDeposit" + PROVIDER);

    private static void require(boolean passed, String reason) {
        if (!passed) throw new IllegalArgumentException(reason);
    }

    private static ClassNode read(byte[] bytes) {
        var node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        return node;
    }

    private static MethodNode exact(ClassNode node, String name, String descriptor) {
        var matches = node.methods.stream().filter(m -> m.name.equals(name) && m.desc.equals(descriptor)).toList();
        require(matches.size() == 1, "Missing or ambiguous method " + node.name + "." + name + descriptor);
        return matches.getFirst();
    }

    private static byte[] canonical(MethodNode method) {
        var node = new ClassNode();
        node.version = V21;
        node.access = ACC_PUBLIC;
        node.name = "MethodImage";
        node.superName = "java/lang/Object";
        node.methods.add(method);
        var writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static MethodInsnNode call(String owner, String name, String descriptor) {
        return new MethodInsnNode(INVOKESTATIC, P + owner, name, descriptor, false);
    }

    private static MethodNode ignoreAutomation(ClassNode node, String name) {
        var method = exact(node, name, BREAK);
        var ordinary = new LabelNode();
        var skip = new InsnList();
        skip.add(new VarInsnNode(ALOAD, 1));
        skip.add(new TypeInsnNode(INSTANCEOF, P + "MachineHarvest$AutomationBreakEvent"));
        skip.add(new JumpInsnNode(IFEQ, ordinary));
        skip.add(new InsnNode(RETURN));
        skip.add(ordinary);
        skip.add(new FrameNode(F_SAME, 0, null, 0, null));
        method.instructions.insert(skip);
        return method;
    }

    private static Set<String> core(ClassNode node, ClassNode donor, boolean arrakis) {
        var enable = exact(node, "onEnable", "()V");
        AbstractInsnNode terminal = enable.instructions.getLast();
        while (terminal != null && terminal.getOpcode() < 0) terminal = terminal.getPrevious();
        require(terminal != null && terminal.getOpcode() == RETURN, "Core does not end at normal enable return");
        var start = new InsnList();
        start.add(new VarInsnNode(ALOAD, 0));
        start.add(call("MachineController", "startIfConfigured", CORE_ARG + "V"));
        enable.instructions.insertBefore(terminal, start);

        var disable = exact(node, "onDisable", "()V");
        var stop = new InsnList();
        stop.add(new VarInsnNode(ALOAD, 0));
        stop.add(call("MachineController", "stop", CORE_ARG + "V"));
        disable.instructions.insert(stop);

        var cmd = exact(node, "onCommand", CMD);
        var legacy = new LabelNode();
        var dispatch = new InsnList();
        dispatch.add(new VarInsnNode(ALOAD, 0));
        dispatch.add(new VarInsnNode(ALOAD, 1));
        dispatch.add(new VarInsnNode(ALOAD, 4));
        dispatch.add(call("MachineController", "command", "(L" + CORE + ";Lorg/bukkit/command/CommandSender;[Ljava/lang/String;)Z"));
        dispatch.add(new JumpInsnNode(IFEQ, legacy));
        dispatch.add(new InsnNode(ICONST_1));
        dispatch.add(new InsnNode(IRETURN));
        dispatch.add(legacy);
        dispatch.add(new FrameNode(F_SAME, 0, null, 0, null));
        cmd.instructions.insert(dispatch);

        String bloom = "isArrakisMachineBloom";
        String desc = BLOCK_ARG + "Z";
        require(node.methods.stream().noneMatch(m -> m.name.equals(bloom) && m.desc.equals(desc)), "Existing machine bloom hook");
        if (arrakis) {
            require(node.fields.stream().anyMatch(f -> f.name.equals("wormEcology") && f.desc.equals("L" + P + "WormEcology;")),
                "Original Arrakis ecology field is missing");
            node.methods.add(exact(donor, bloom, desc));
        } else {
            var fallback = new MethodNode(0, bloom, desc, null, null);
            fallback.instructions.add(new InsnNode(ICONST_0));
            fallback.instructions.add(new InsnNode(IRETURN));
            node.methods.add(fallback);
        }
        ignoreAutomation(node, "onSpice");
        return Set.of("onEnable()V", "onDisable()V", "onCommand" + CMD, "onSpice" + BREAK, bloom + desc);
    }

    private static void producer(MethodNode node, int expected) {
        int replaced = 0;
        for (var instruction : node.instructions.toArray()) {
            if (!(instruction instanceof MethodInsnNode original) || original.getOpcode() != INVOKEINTERFACE
                || !original.owner.equals(BLOCK) || !original.name.equals("setType") || !original.desc.equals("(Lorg/bukkit/Material;)V")) continue;
            node.instructions.set(instruction, call("MachineDepositGeneration", "placeRetained", "(L" + BLOCK + ";Lorg/bukkit/Material;)V"));
            replaced++;
        }
        require(replaced == expected, "Unexpected number of retained native spice producer sites: " + replaced);
    }

    private static Set<String> crawlPredation(ClassNode node) {
        var tick = exact(node, "tick", "()V");
        int patched = 0;
        for (var instruction : tick.instructions.toArray()) {
            if (!(instruction instanceof MethodInsnNode old) || !old.owner.equals("com/destroystokyo/paper/entity/Pathfinder")
                || !old.name.equals("moveTo") || !old.desc.equals("(Lorg/bukkit/entity/LivingEntity;D)Z")) continue;
            var speed = old.getPrevious();
            var target = speed.getPrevious();
            var path = target.getPrevious();
            var discard = old.getNext();
            require(speed instanceof LdcInsnNode constant && Double.valueOf(1.3).equals(constant.cst)
                && target.getOpcode() == ALOAD && path instanceof MethodInsnNode getter
                && getter.owner.equals("org/bukkit/entity/Frog") && getter.name.equals("getPathfinder") && discard.getOpcode() == POP,
                "Unexpected retained Little Maker pursuit instructions");
            tick.instructions.remove(path);
            tick.instructions.remove(speed);
            tick.instructions.set(old, call("MakerCrawl", "hunt", "(Lorg/bukkit/entity/Frog;Lorg/bukkit/entity/LivingEntity;)V"));
            tick.instructions.remove(discard);
            patched++;
        }
        require(patched == 1, "Expected one retained Little Maker pursuit call");
        return Set.of("tick()V");
    }
    private static String hideNewborn(ClassNode node) {
        String name = "lambda$releaseMakers$2";
        String desc = "(Lorg/bukkit/entity/Frog;)V";
        var method = exact(node, name, desc);
        var returns = Arrays.stream(method.instructions.toArray()).filter(i -> i.getOpcode() == RETURN).toList();
        require(returns.size() == 1, "Unexpected newborn carrier initialization paths");
        var hidden = new InsnList();
        hidden.add(new VarInsnNode(ALOAD, 1));
        hidden.add(new InsnNode(ICONST_1));
        hidden.add(new MethodInsnNode(INVOKEINTERFACE, "org/bukkit/entity/Frog", "setInvisible", "(Z)V", true));
        method.instructions.insertBefore(returns.getFirst(), hidden);
        return name + desc;
    }
    private static String baseName(String name, boolean arrakis) {
        return P + (arrakis ? name : "SalusaV2" + name);
    }

    private static boolean visual(String name, boolean arrakis) {
        return Set.of(baseName("MakerSkin", arrakis), baseName("WormMakerModels", arrakis),
            baseName("WormMakerModels$Entry", arrakis)).contains(name);
    }

    private static byte[] visualClass(ClassNode retained, ClassNode source, byte[] bytes, boolean arrakis) {
        String unprefixed = retained.name.substring(P.length()).replaceFirst("^SalusaV2", "");
        require(source.name.equals(P + unprefixed), "Wrong visual donor: " + source.name);
        ClassNode replacement = source;
        if (arrakis && unprefixed.equals("WormMakerModels")) {
            int removed = replacement.methods.size();
            replacement.methods.removeIf(method -> method.name.equals("<init>") && method.desc.contains("L" + P + "WormWorldProfile;"));
            require(removed == replacement.methods.size() + 1, "Expected one unused Arrakis profile overload");
        }
        if (!arrakis) {
            var remapped = new ClassNode();
            var names = new HashMap<String, String>();
            for (String id : Set.of("MakerSkin", "WormMakerModels", "WormMakerModels$Entry", "SandwormModel",
                "WormLifeCycle", "WormLifeCycle$Stage", "WormWorldProfile"))
                names.put(P + id, baseName(id, false));
            new ClassReader(bytes).accept(new ClassRemapper(remapped, new SimpleRemapper(names)), 0);
            replacement = remapped;
        }
        require(replacement.name.equals(retained.name), "Relocated visual name changed");
        if (unprefixed.equals("MakerSkin")) {
            exact(replacement, "<init>", "(Lorg/bukkit/entity/Entity;ZLorg/bukkit/NamespacedKey;)V");
            exact(replacement, "isMaker", "()Z");
            exact(replacement, "tick", "()Z");
            exact(replacement, "remove", "()V");
        } else if (unprefixed.equals("WormMakerModels")) {
            String profile = arrakis ? "" : "L" + baseName("WormWorldProfile", false) + ";";
            exact(replacement, "<init>", "(L" + CORE + ";Lorg/bukkit/NamespacedKey;" + profile + ")V");
            exact(replacement, "show", "(Lorg/bukkit/entity/Frog;L" + baseName("WormLifeCycle$Stage", arrakis) + ";)V");
            exact(replacement, "close", "()V");
        }
        var writer = new ClassWriter(0);
        replacement.accept(writer);
        return writer.toByteArray();
    }
    private static byte[] merge(byte[] retained, byte[] donorBytes, boolean arrakis) {
        var node = read(retained);
        var donor = read(donorBytes);
        if (visual(node.name, arrakis)) return visualClass(node, donor, donorBytes, arrakis);
        var original = new HashMap<String, byte[]>();
        for (var method : node.methods) original.put(method.name + method.desc, canonical(method));
        String nativeEcology = P + (arrakis ? "WormEcology" : "SalusaV2WormEcology");
        Set<String> touched;
        if (node.name.equals(CORE)) {
            require(donor.name.equals(CORE), "Wrong Core donor");
            touched = core(node, donor, arrakis);
        } else if (node.name.equals(nativeEcology)) {
            producer(exact(node, "markMakersSpice", BLOCK_ARG + "V"), 1);
            ignoreAutomation(node, "onMakersSpiceBreak");
            touched = Set.of("markMakersSpice" + BLOCK_ARG + "V", "onMakersSpiceBreak" + BREAK, hideNewborn(node));
        } else if (node.name.equals(P + (arrakis ? "MakerEcologyActions" : "SalusaV2MakerEcologyActions"))) {
            touched = crawlPredation(node);
        } else if (node.name.equals(nativeEcology + "$Bloom")) {
            producer(exact(node, "run", "()V"), arrakis ? 1 : 2);
            touched = Set.of("run()V");
        } else {
            require(!arrakis && node.name.equals(P + "SalusaV2SalusaWorms") && donor.name.equals(P + "SalusaWorms"), "Wrong Salusa donor");
            var adapted = new ClassNode();
            new ClassReader(donorBytes).accept(new ClassRemapper(adapted, new SimpleRemapper(Map.of(
                P + "SalusaWorms", P + "SalusaV2SalusaWorms", P + "WormEcology", P + "SalusaV2WormEcology"))), 0);
            require(node.methods.stream().noneMatch(m -> m.name.equals("machineDeposit") && m.desc.equals(PROVIDER)), "Existing Salusa machine provider");
            node.methods.add(exact(adapted, "machineDeposit", PROVIDER));
            touched = Set.of("machineDeposit" + PROVIDER);
        }

        var writer = new ClassWriter(new ClassReader(retained), ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        byte[] output = writer.toByteArray();
        var seen = new HashSet<String>();
        for (var method : read(output).methods) {
            String id = method.name + method.desc;
            require(seen.add(id), "Duplicate method " + id);
            if (!touched.contains(id)) require(Arrays.equals(original.get(id), canonical(method)), "Unrelated method changed: " + id);
        }
        var expected = new HashSet<>(original.keySet());
        touched.stream().filter(ADDITIONS::contains).forEach(expected::add);
        require(expected.equals(seen), "Unexpected method inventory change at " + node.name);
        return output;
    }

    public static void main(String[] args) throws Exception {
        require(args.length == 4 && Set.of("arrakis", "kaitain").contains(args[0]), "Usage: role before.class donor.class after.class");
        Files.write(Path.of(args[3]), merge(Files.readAllBytes(Path.of(args[1])), Files.readAllBytes(Path.of(args[2])), args[0].equals("arrakis")));
    }
}
