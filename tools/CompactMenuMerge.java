import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodNode;

class CompactMenuMerge {
    private static final String GUI = "com/dunerealms/gui/";
    private static final Map<String, Set<String>> TARGETS = Map.of(
            GUI + "DuneGUI", Set.of("guildReturnMenu"),
            GUI + "QuestMenus", Set.of("roleJournal"),
            GUI + "SuppliedMenus", Set.of("command", "route"),
            "com/dunerealms/menus/DuneMenusPlugin", Set.of("openMenu", "presentService", "onTabComplete"),
            "com/example/dunelobby/DuneLobby", Set.of("entityInteract", "departure", "depart"));


    public static void main(String[] args) throws Exception {
        if (args.length != 3) throw new IllegalArgumentException("Expected retained, donor and output classes");
        var retainedReader = new ClassReader(Files.readAllBytes(Path.of(args[0])));
        var retained = parse(retainedReader);
        var donor = parse(new ClassReader(Files.readAllBytes(Path.of(args[1]))));
        if (retained.name.equals("com/dunerealms/gui/MenuDocument") || retained.name.equals("com/dunerealms/menus/SuppliedDocument")) {
            int expected = retained.name.endsWith("/MenuDocument") ? 6 : 7;
            int changed = 0;
            for (var method : retained.methods) {
                if (!method.name.equals("html") || org.objectweb.asm.Type.getArgumentTypes(method.desc).length != expected) continue;
                for (var instruction : method.instructions.toArray()) {
                    if (instruction instanceof org.objectweb.asm.tree.MethodInsnNode call && call.owner.endsWith("/MenuPolish"))
                        throw new IllegalArgumentException("Style already installed");
                    if (instruction.getOpcode() == org.objectweb.asm.Opcodes.ARETURN)
                        method.instructions.insertBefore(instruction, new org.objectweb.asm.tree.MethodInsnNode(
                            org.objectweb.asm.Opcodes.INVOKESTATIC, retained.name.substring(0,retained.name.lastIndexOf('/')+1)+"MenuPolish",
                            "apply", "(Ljava/lang/String;)Ljava/lang/String;", false));
                }
                changed++;
            }
            if (changed != 1) throw new IllegalArgumentException("Unexpected document overloads");
            var writer = new ClassWriter(retainedReader, 0); retained.accept(writer);
            Files.write(Path.of(args[2]), writer.toByteArray()); return;
        }
        var targets = TARGETS.get(retained.name);
        if (targets == null || !retained.name.equals(donor.name)) throw new IllegalArgumentException("Unexpected overlay class");
        var additions = new LinkedHashMap<String, MethodNode>();
        var renamed = new HashMap<String, String>();
        for (String target : targets.stream().sorted().toList()) {
            var method = donor.methods.stream().filter(m -> m.name.equals(target)).toList();
            if (method.size() != 1) throw new IllegalArgumentException("Expected one donor method " + target);
            prepare(donor, method.getFirst(), additions, renamed);
        }
        for (var entry : additions.entrySet()) {
            var method = entry.getValue();
            if (!targets.contains(method.name) &&
                    retained.methods.stream().anyMatch(old -> old.name.equals(method.name) && old.desc.equals(method.desc))) {
                throw new IllegalArgumentException("Unexpected existing helper " + method.name);
            }
            retained.methods.removeIf(old -> old.name.equals(method.name) && old.desc.equals(method.desc));
            retained.methods.add(method);
        }
        var writer = new ClassWriter(retainedReader, 0);
        retained.accept(writer);
        Files.write(Path.of(args[2]), writer.toByteArray());
    }

    private static void prepare(ClassNode donor, MethodNode method, Map<String, MethodNode> copies,
                                Map<String, String> renamed) {
        String key = method.name + method.desc;
        if (copies.putIfAbsent(key, method) != null) return;
        for (var instruction : method.instructions) {
            if (!(instruction instanceof InvokeDynamicInsnNode dynamic)) continue;
            for (int i = 0; i < dynamic.bsmArgs.length; i++) {
                if (!(dynamic.bsmArgs[i] instanceof Handle handle) || !handle.getOwner().equals(donor.name) ||
                        !handle.getName().startsWith("lambda$")) continue;
                String original = handle.getName() + handle.getDesc();
                String replacement = renamed.get(original);
                if (replacement == null) {
                    var helper = donor.methods.stream().filter(m -> m.name.equals(handle.getName()) &&
                            m.desc.equals(handle.getDesc())).findFirst().orElseThrow();
                    replacement = "compactMenu$" + handle.getName();
                    renamed.put(original, replacement);
                    helper.name = replacement;
                    prepare(donor, helper, copies, renamed);
                }
                dynamic.bsmArgs[i] = new Handle(handle.getTag(), handle.getOwner(), replacement,
                        handle.getDesc(), handle.isInterface());
            }
        }
    }

    private static ClassNode parse(ClassReader reader) {
        var node = new ClassNode();
        reader.accept(node, 0);
        return node;
    }
}
