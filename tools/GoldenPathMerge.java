import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.*;

class GoldenPathMerge implements Opcodes {
    private static final String JARVIS = "com/dunerealms/jarvis/";
    private static final String GUI = "com/dunerealms/gui/";
    private static final String PLUGIN = "Lorg/bukkit/plugin/java/JavaPlugin;";

    public static void main(String[] args) throws Exception {
        if (args.length != 3) throw new IllegalArgumentException("Expected retained, donor, output");
        var reader = new ClassReader(Files.readAllBytes(Path.of(args[0])));
        var old = parse(reader);
        var donor = parse(new ClassReader(Files.readAllBytes(Path.of(args[1]))));
        if (!old.name.equals(donor.name)) throw new IllegalArgumentException("Class mismatch");
        switch (old.name) {
            case GUI + "PolQuestNpc" -> copy(old, donor, "roles", "role", "initial", "initialDelivery",
                    "ensure", "imperialAppearance", "where", "move", "interact", "nativeContact");
            case JARVIS + "StarterKitFlow" -> copy(old, donor, "supplyTurnin");
            case JARVIS + "QuestObservations" -> {
                copy(old, donor, "supply", "letoContact", "letoGather");
                var constructor = unique(old, "<init>");
                if (!constructor.desc.equals("(" + PLUGIN + "L" + JARVIS + "SharedGameApi;Ljava/lang/String;)V")) {
                    throw new IllegalArgumentException("Unexpected retained quest constructor");
                }
                var end = Arrays.stream(constructor.instructions.toArray()).filter(i -> i.getOpcode() == RETURN).toList();
                if (end.size() != 1) throw new IllegalArgumentException("Expected one quest constructor exit");
                var hook = new InsnList();
                hook.add(new VarInsnNode(ALOAD, 1));
                hook.add(new VarInsnNode(ALOAD, 0));
                hook.add(new VarInsnNode(ALOAD, 3));
                hook.add(call(JARVIS + "LetoQuestObservations", "register",
                        "(" + PLUGIN + "L" + JARVIS + "QuestObservations;Ljava/lang/String;)V"));
                constructor.instructions.insertBefore(end.getFirst(), hook);
                constructor.maxStack = Math.max(constructor.maxStack, 3);
            }
            case JARVIS + "ExchangeInventory" -> {
                copy(old, donor, "supplyItem", "supplyReceipts");
                var init = unique(old, "<clinit>");
                init.instructions.insertBefore(fieldWrite(init, old.name, "SUPPLIES", PUTSTATIC),
                        call(JARVIS + "LetoQuestObservations", "extendSupplies", "(Ljava/util/List;)Ljava/util/List;"));
            }
            case JARVIS + "JarvisTranslator" -> {
                var enable = unique(old, "onEnable");
                var hook = new InsnList();
                hook.add(new VarInsnNode(ALOAD, 0));
                loadField(old, hook, "api", JARVIS + "SharedGameApi");
                loadField(old, hook, "exchangeInventory", JARVIS + "ExchangeInventory");
                loadField(old, hook, "serverKey", "java/lang/String");
                hook.add(call(JARVIS + "LetoQuestRewards", "register",
                        "(" + PLUGIN + "L" + JARVIS + "SharedGameApi;L" + JARVIS + "ExchangeInventory;Ljava/lang/String;)V"));
                enable.instructions.insert(fieldWrite(enable, old.name, "questObservations", PUTFIELD), hook);
                enable.maxStack = Math.max(enable.maxStack, 4);
            }
            default -> throw new IllegalArgumentException("Unexpected quest graft target " + old.name);
        }
        var writer = new ClassWriter(reader, 0);
        old.accept(writer);
        Files.write(Path.of(args[2]), writer.toByteArray());
    }

    private static void copy(ClassNode old, ClassNode donor, String... names) {
        var copied = new HashSet<String>();
        for (String name : names) {
            var method = unique(donor, name);
            var prior = old.methods.stream().filter(m -> m.name.equals(name) && m.desc.equals(method.desc)).findFirst();
            if (prior.isEmpty() && !Set.of("roles", "role", "letoContact", "letoGather").contains(name)) {
                throw new IllegalArgumentException("Missing retained method " + name);
            }
            prior.ifPresent(old.methods::remove);
            copyMethod(old, donor, method, copied);
        }
    }

    private static void copyMethod(ClassNode old, ClassNode donor, MethodNode method, Set<String> copied) {
        if (!copied.add(method.name + method.desc)) return;
        var clone = new MethodNode(method.access, method.name, method.desc, method.signature, method.exceptions.toArray(String[]::new));
        method.accept(clone);
        if (clone.name.startsWith("lambda$")) clone.name = "goldenPath$" + clone.name;
        if (old.methods.stream().anyMatch(m -> m.name.equals(clone.name) && m.desc.equals(clone.desc))) {
            throw new IllegalArgumentException("Duplicate method " + clone.name);
        }
        for (var instruction : clone.instructions) {
            if (!(instruction instanceof InvokeDynamicInsnNode dynamic)) continue;
            for (int i = 0; i < dynamic.bsmArgs.length; i++) {
                if (!(dynamic.bsmArgs[i] instanceof Handle handle) || !handle.getOwner().equals(donor.name)
                        || !handle.getName().startsWith("lambda$")) continue;
                var target = donor.methods.stream().filter(m -> m.name.equals(handle.getName())
                        && m.desc.equals(handle.getDesc())).findFirst().orElseThrow();
                copyMethod(old, donor, target, copied);
                dynamic.bsmArgs[i] = new Handle(handle.getTag(), handle.getOwner(),
                        "goldenPath$" + handle.getName(), handle.getDesc(), handle.isInterface());
            }
        }
        old.methods.add(clone);
    }

    private static void loadField(ClassNode owner, InsnList hook, String field, String type) {
        String desc = "L" + type + ";";
        if (owner.fields.stream().noneMatch(f -> f.name.equals(field) && f.desc.equals(desc))) {
            throw new IllegalArgumentException("Missing retained field " + field);
        }
        hook.add(new VarInsnNode(ALOAD, 0));
        hook.add(new FieldInsnNode(GETFIELD, owner.name, field, desc));
    }

    private static FieldInsnNode fieldWrite(MethodNode method, String owner, String name, int opcode) {
        var fields = Arrays.stream(method.instructions.toArray()).filter(i -> i instanceof FieldInsnNode f
                && f.getOpcode() == opcode && f.owner.equals(owner) && f.name.equals(name)).toList();
        if (fields.size() != 1) throw new IllegalArgumentException("Expected one write to " + name);
        return (FieldInsnNode) fields.getFirst();
    }

    private static MethodInsnNode call(String owner, String name, String desc) {
        return new MethodInsnNode(INVOKESTATIC, owner, name, desc, false);
    }

    private static MethodNode unique(ClassNode node, String name) {
        var methods = node.methods.stream().filter(m -> m.name.equals(name)).toList();
        if (methods.size() != 1) throw new IllegalArgumentException("Expected one " + node.name + "." + name);
        return methods.getFirst();
    }

    private static ClassNode parse(ClassReader reader) {
        var node = new ClassNode();
        reader.accept(node, 0);
        return node;
    }
}
