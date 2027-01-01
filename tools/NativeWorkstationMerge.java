import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

class NativeWorkstationMerge {
    private static final String PKG = "com/dunerealms/jarvis/";
    private static final String OWNER = PKG + "ItemMetadataOverlay";
    private static final String EVENTS = "org/bukkit/event/";
    private static final String INVENTORY = EVENTS + "inventory/";
    private static final String BLOCK = EVENTS + "block/";
    private static final String ITEM = "Lorg/bukkit/inventory/ItemStack;";
    private static final Map<String, String> ORIGINS = Map.of(
            "craft", INVENTORY + "PrepareItemCraftEvent", "smelt", INVENTORY + "FurnaceSmeltEvent",
            "smith", INVENTORY + "PrepareSmithingEvent", "campfire", BLOCK + "BlockCookEvent");

    public static void main(String[] args) throws Exception {
        if (args.length != 3) throw new IllegalArgumentException("Expected baseline, donor and output classes");
        var reader = new ClassReader(Files.readAllBytes(Path.of(args[0])));
        var retained = parse(reader);
        var donor = parse(new ClassReader(Files.readAllBytes(Path.of(args[1]))));
        if (!OWNER.equals(retained.name) || !OWNER.equals(donor.name) ||
                retained.methods.stream().anyMatch(method -> method.name.equals("startWorkstationOrigins"))) {
            throw new IllegalArgumentException("Unexpected retained workstation implementation");
        }
        retained.methods.remove(method(retained, "stonecut", "(L" + INVENTORY + "InventoryClickEvent;)V"));
        retained.methods.add(method(donor, "startWorkstationOrigins", "()V"));
        var startup = method(retained, "registerCrafter", "()V");
        var started = Arrays.stream(startup.instructions.toArray()).filter(i ->
                i instanceof FieldInsnNode field && field.getOpcode() == Opcodes.PUTFIELD && field.owner.equals(OWNER)
                        && field.name.equals("crafterRegistered") && field.desc.equals("Z")).toList();
        if (started.size() != 1) throw new IllegalArgumentException("Expected one native registration guard");
        var newListener = new InsnList();
        newListener.add(new VarInsnNode(Opcodes.ALOAD, 0));
        newListener.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, OWNER, "startWorkstationOrigins", "()V", false));
        startup.instructions.insert(started.getFirst(), newListener);
        for (var output : ORIGINS.entrySet()) origin(retained, output.getKey(), output.getValue());
        var writer = new ClassWriter(reader, 0);
        retained.accept(writer);
        Files.write(Path.of(args[2]), writer.toByteArray());
    }

    private static void origin(ClassNode retained, String name, String event) {
        var method = method(retained, name, "(L" + event + ";)V");
        var calls = Arrays.stream(method.instructions.toArray()).filter(i ->
                i instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESTATIC &&
                        call.owner.equals(PKG + "ItemOrigin") && call.name.equals("created") &&
                        call.desc.equals("(" + ITEM + ")V")).toList();
        if (calls.size() != 1) throw new IllegalArgumentException("Expected one retained origin call in " + name);
        String eventType = name.equals("craft") || name.equals("smith") ? INVENTORY + "InventoryEvent" : BLOCK + "BlockEvent";
        method.instructions.insertBefore(calls.getFirst(), new VarInsnNode(Opcodes.ALOAD, 1));
        method.instructions.set(calls.getFirst(), new MethodInsnNode(Opcodes.INVOKESTATIC, PKG + "WorkstationOrigins",
                "originAt", "(" + ITEM + "L" + eventType + ";)V", false));
        method.maxStack = Math.max(method.maxStack, 2);
    }

    private static MethodNode method(ClassNode node, String name, String desc) {
        return node.methods.stream().filter(m -> m.name.equals(name) && m.desc.equals(desc))
                .findFirst().orElseThrow(() -> new IllegalArgumentException("Missing expected method " + name));
    }

    private static ClassNode parse(ClassReader reader) {
        var node = new ClassNode();
        reader.accept(node, 0);
        return node;
    }
}
