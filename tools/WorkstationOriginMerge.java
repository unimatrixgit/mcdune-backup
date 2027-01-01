import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Set;
import jdk.internal.org.objectweb.asm.ClassReader;
import jdk.internal.org.objectweb.asm.ClassWriter;
import jdk.internal.org.objectweb.asm.Opcodes;
import jdk.internal.org.objectweb.asm.tree.ClassNode;
import jdk.internal.org.objectweb.asm.tree.InsnList;
import jdk.internal.org.objectweb.asm.tree.MethodInsnNode;
import jdk.internal.org.objectweb.asm.tree.MethodNode;
import jdk.internal.org.objectweb.asm.tree.VarInsnNode;

class WorkstationOriginMerge {
    private static final String OWNER = "com/dunerealms/jarvis/ItemMetadataOverlay";
    private static final String OLD_STONECUT = "(Lio/papermc/paper/event/player/PlayerStonecutterRecipeSelectEvent;)V";
    private static final String SERVER_LOAD = "(Lorg/bukkit/event/server/ServerLoadEvent;)V";
    private static final Set<String> DONOR_METHODS = Set.of("stonecut", "createdOutput", "automatedCraft", "registerCrafter");

    public static void main(String[] args) throws Exception {
        if (args.length != 3) throw new IllegalArgumentException("Expected baseline, donor and output class files");
        var reader = new ClassReader(Files.readAllBytes(Path.of(args[0])));
        var baseline = parse(reader);
        var donor = parse(new ClassReader(Files.readAllBytes(Path.of(args[1]))));
        if (!OWNER.equals(baseline.name) || !OWNER.equals(donor.name)) throw new IllegalArgumentException("Unexpected overlay class");
        if (baseline.fields.stream().anyMatch(field -> field.name.equals("crafterRegistered"))) {
            throw new IllegalArgumentException("Baseline already has the workstation overlay");
        }
        var state = donor.fields.stream()
                .filter(field -> field.name.equals("crafterRegistered") && field.desc.equals("Z"))
                .findFirst().orElseThrow();
        baseline.fields.add(state);
        var obsolete = method(baseline, "stonecut", OLD_STONECUT);
        baseline.methods.remove(obsolete);
        var copies = new ArrayList<MethodNode>();
        for (var candidate : donor.methods) {
            if (DONOR_METHODS.contains(candidate.name) || candidate.name.startsWith("lambda$registerCrafter$")) {
                copies.add(candidate);
            }
        }
        if (copies.size() != 5 || !copies.stream().map(m -> m.name).toList().containsAll(DONOR_METHODS)) {
            throw new IllegalArgumentException("Unexpected workstation method set");
        }
        for (var candidate : copies) {
            if (baseline.methods.stream().anyMatch(m -> m.name.equals(candidate.name) && m.desc.equals(candidate.desc))) {
                throw new IllegalArgumentException("Duplicate method " + candidate.name);
            }
        }
        baseline.methods.addAll(copies);
        var startup = method(baseline, "serverLoaded", SERVER_LOAD);
        var instructions = new InsnList();
        instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, OWNER, "registerCrafter", "()V", false));
        startup.instructions.insert(instructions);
        startup.maxStack = Math.max(startup.maxStack, 1);
        var writer = new ClassWriter(reader, 0);
        baseline.accept(writer);
        Files.write(Path.of(args[2]), writer.toByteArray());
    }

    private static ClassNode parse(ClassReader reader) {
        var node = new ClassNode();
        reader.accept(node, 0);
        return node;
    }

    private static MethodNode method(ClassNode node, String name, String descriptor) {
        return node.methods.stream().filter(m -> m.name.equals(name) && m.desc.equals(descriptor))
                .findFirst().orElseThrow(() -> new IllegalArgumentException("Missing retained method " + name));
    }
}
