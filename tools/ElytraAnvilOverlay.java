import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

class ElytraAnvilOverlay {
    private static final String PKG = "com/dunerealms/jarvis/";
    private static final String TRANSLATOR = PKG + "JarvisTranslator";
    private static final Map<String, String> STARTUP_FIELDS = Map.of(
            "exchangeInventory", "L" + PKG + "ExchangeInventory;",
            "questObservations", "L" + PKG + "QuestObservations;",
            "serverKey", "Ljava/lang/String;");

    public static void main(String[] args) throws Exception {
        if (args.length != 3) throw new IllegalArgumentException("Expected baseline, donor and output directories");
        var old = Path.of(args[0]);
        var donor = Path.of(args[1]);
        var output = Path.of(args[2]);
        for (String name : Set.of("JarvisTranslator", "ExchangeInventory", "QuestObservations")) {
            var reader = new ClassReader(Files.readAllBytes(old.resolve(name + ".class")));
            var retained = parse(reader);
            var compiled = parse(new ClassReader(Files.readAllBytes(donor.resolve(name + ".class"))));
            if (!retained.name.equals(PKG + name) || !compiled.name.equals(retained.name)) {
                throw new IllegalArgumentException("Unexpected archive owner " + name);
            }
            switch (name) {
                case "JarvisTranslator" -> register(retained);
                case "ExchangeInventory" -> {
                    append(retained, compiled, Set.of("recordElytraMerge", "mergedFlightReceipts",
                            "lambda$recordElytraMerge$10", "lambda$mergedFlightReceipts$11"));
                    var receipt = PKG + "ExchangeInventory$MergedFlight";
                    if (retained.nestMembers == null || !compiled.nestMembers.contains(receipt)
                            || retained.nestMembers.contains(receipt)) throw new IllegalArgumentException("Unexpected receipt nest");
                    retained.nestMembers.add(receipt);
                    var entry = compiled.innerClasses.stream().filter(inner -> inner.name.equals(receipt)).findFirst().orElseThrow();
                    retained.innerClasses.add(entry);
                }
                case "QuestObservations" -> append(retained, compiled, Set.of("mergedElytra"));
                default -> throw new AssertionError(name);
            }
            var writer = new ClassWriter(reader, 0);
            retained.accept(writer);
            Files.write(output.resolve(name + ".class"), writer.toByteArray());
        }
    }

    private static void register(ClassNode retained) {
        var startup = retained.methods.stream().filter(m -> m.name.equals("onEnable") && m.desc.equals("()V"))
                .findFirst().orElseThrow();
        for (var field : STARTUP_FIELDS.entrySet()) {
            if (retained.fields.stream().noneMatch(f -> f.name.equals(field.getKey()) && f.desc.equals(field.getValue()))) {
                throw new IllegalArgumentException("Missing Elytra startup field " + field.getKey());
            }
        }
        var sites = Arrays.stream(startup.instructions.toArray()).filter(i ->
                i instanceof FieldInsnNode f && f.getOpcode() == Opcodes.PUTFIELD && f.owner.equals(TRANSLATOR)
                        && f.name.equals("questObservations") && f.desc.equals(STARTUP_FIELDS.get(f.name))).toList();
        if (sites.size() != 1) throw new IllegalArgumentException("Expected one quest observation initialization");
        var register = new InsnList();
        register.add(new VarInsnNode(Opcodes.ALOAD, 0));
        for (String field : Arrays.asList("exchangeInventory", "questObservations", "serverKey")) {
            register.add(new VarInsnNode(Opcodes.ALOAD, 0));
            register.add(new FieldInsnNode(Opcodes.GETFIELD, TRANSLATOR, field, STARTUP_FIELDS.get(field)));
        }
        String descriptor = "(Lorg/bukkit/plugin/Plugin;" + STARTUP_FIELDS.get("exchangeInventory")
                + STARTUP_FIELDS.get("questObservations") + STARTUP_FIELDS.get("serverKey") + ")V";
        register.add(new MethodInsnNode(Opcodes.INVOKESTATIC, PKG + "ElytraAnvil", "register", descriptor, false));
        startup.instructions.insert(sites.getFirst(), register);
        startup.maxStack = Math.max(startup.maxStack, 4);
    }

    private static void append(ClassNode retained, ClassNode donor, Set<String> names) {
        if (retained.methods.stream().anyMatch(method -> names.contains(method.name))) {
            throw new IllegalArgumentException("Baseline already contains Elytra merge methods");
        }
        var methods = new ArrayList<>(donor.methods.stream().filter(method -> names.contains(method.name)).toList());
        if (methods.size() != names.size()) throw new IllegalArgumentException("Incomplete donor methods");
        retained.methods.addAll(methods);
    }

    private static ClassNode parse(ClassReader reader) {
        var node = new ClassNode();
        reader.accept(node, 0);
        return node;
    }
}
