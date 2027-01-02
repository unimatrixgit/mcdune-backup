import java.nio.file.Files;
import java.nio.file.Path;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

class WoodcuttingOriginMerge {
    private static final String OWNER = "io/gitlab/jumperdenfer/features/WoodCuttingFeature";
    private static final String PRODUCER = "dropProducedPlanks";
    private static final String DROP = "(Lorg/bukkit/Location;Lorg/bukkit/inventory/ItemStack;)Lorg/bukkit/entity/Item;";
    private static final String WRAPPER = "(Lorg/bukkit/World;" + DROP.substring(1);

    public static void main(String[] args) throws Exception {
        if (args.length != 3) throw new IllegalArgumentException("Expected baseline, donor and output classes");
        var retainedBytes = Files.readAllBytes(Path.of(args[0]));
        var retainedReader = new ClassReader(retainedBytes);
        var retained = parse(retainedReader);
        var donor = parse(new ClassReader(Files.readAllBytes(Path.of(args[1]))));
        if (!OWNER.equals(retained.name) || !OWNER.equals(donor.name) ||
                retained.methods.stream().anyMatch(method -> method.name.equals(PRODUCER))) {
            throw new IllegalArgumentException("Unexpected vendor class");
        }
        var listener = retained.methods.stream().filter(method -> method.name.equals("onBlockPlace") &&
                method.desc.equals("(Lorg/bukkit/event/block/BlockPlaceEvent;)V")).findFirst().orElseThrow();
        var drops = java.util.Arrays.stream(listener.instructions.toArray()).filter(instruction ->
                instruction instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKEINTERFACE &&
                call.owner.equals("org/bukkit/World") && call.name.equals("dropItem") && call.desc.equals(DROP)).toList();
        if (drops.size() != 1) throw new IllegalArgumentException("Expected exactly one sawmill output call");
        listener.instructions.set(drops.getFirst(), new MethodInsnNode(Opcodes.INVOKESTATIC, OWNER, PRODUCER, WRAPPER, false));
        retained.methods.add(donor.methods.stream().filter(method ->
                method.name.equals(PRODUCER) && method.desc.equals(WRAPPER)).findFirst().orElseThrow());
        var writer = new ClassWriter(retainedReader, 0);
        retained.accept(writer);
        Files.write(Path.of(args[2]), writer.toByteArray());
    }

    private static ClassNode parse(ClassReader reader) {
        var node = new ClassNode();
        reader.accept(node, 0);
        return node;
    }
}
