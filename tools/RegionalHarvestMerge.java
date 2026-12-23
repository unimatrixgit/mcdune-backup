import java.nio.file.Files;
import java.nio.file.Path;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.*;

class RegionalHarvestMerge {
    private static final String JARVIS = "com/dunerealms/jarvis/RegionalCooking";
    private static final String GUI = "com/dunerealms/gui/RegionalCookbook";
    private static final String TERRAIN = "com/example/duneterrain/DuneTerrain";
    private static final String PLUGIN = "Lorg/bukkit/plugin/Plugin;";
    private static final String START = "(" + PLUGIN + "Lcom/dunerealms/jarvis/ItemMetadataOverlay;"
        + "Lcom/dunerealms/jarvis/SurvivalFoodRecipes;)V";
    private static final String WORLD_PLUGIN_START = "(" + PLUGIN + "L" + JARVIS + ";Ljava/lang/String;)V";

    public static void main(String[] args) throws Exception {
        if (args.length != 3) throw new IllegalArgumentException("Expected retained, donor and output");
        var reader = new ClassReader(Files.readAllBytes(Path.of(args[0])));
        ClassNode retained = parse(reader);
        ClassNode donor = parse(new ClassReader(Files.readAllBytes(Path.of(args[1]))));
        if (!retained.name.equals(donor.name)) throw new IllegalArgumentException("Class identity changed");
        if (retained.name.equals(JARVIS)) {
            MethodNode start = method(retained, "start", START);
            MethodInsnNode acquisition = uniqueCall(start, "com/dunerealms/jarvis/RegionalFoodAcquisition", "<init>",
                "(" + PLUGIN + "L" + JARVIS + ";)V");
            // Discover the actual local slots from the retained immediately preceding NEW/DUP loads.
            if (!(acquisition.getPrevious() instanceof VarInsnNode cooking) || cooking.getOpcode() != Opcodes.ALOAD
                || !(cooking.getPrevious() instanceof VarInsnNode plugin) || plugin.getOpcode() != Opcodes.ALOAD)
                throw new IllegalArgumentException("Acquisition arguments changed");
            MethodInsnNode config = uniqueCall(start, "org/bukkit/configuration/file/FileConfiguration", "getString",
                "(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;");
            if (!(config.getNext() instanceof VarInsnNode server) || server.getOpcode() != Opcodes.ASTORE)
                throw new IllegalArgumentException("Server key lookup changed");
            for (String type : new String[]{"HazelnutPods", "SeaSaltHarvest"}) {
                var instructions = new InsnList();
                instructions.add(new VarInsnNode(Opcodes.ALOAD, plugin.var));
                instructions.add(new VarInsnNode(Opcodes.ALOAD, cooking.var));
                instructions.add(new VarInsnNode(Opcodes.ALOAD, server.var));
                instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "com/dunerealms/jarvis/" + type,
                    "start", WORLD_PLUGIN_START, false));
                // The original allocation is discarded before starting our listeners.
                var discarded = acquisition.getNext();
                if (discarded.getOpcode() != Opcodes.POP) throw new IllegalArgumentException("Acquisition allocation no longer discarded");
                start.instructions.insert(discarded, instructions);
            }
            MethodNode old = method(retained, "recipes", "()Ljava/util/List;");
            MethodNode replacement = method(donor, "recipes", "()Ljava/util/List;");
            if (old.access != replacement.access) throw new IllegalArgumentException("Recipe method contract changed");
            retained.methods.set(retained.methods.indexOf(old), replacement);
        } else if (retained.name.equals(GUI)) {
            replace(retained, donor, "load", "(Lorg/bukkit/plugin/java/JavaPlugin;)L" + GUI + ";");
            replace(retained, donor, "operation", "(Ljava/lang/String;)Ljava/lang/String;");
            replace(retained, donor, "lambda$region$3", "(Ljava/lang/String;L" + GUI + "$Entry;)Z");
        } else if (retained.name.equals(TERRAIN)) {
            MethodNode enable = method(retained, "onEnable", "()V");
            MethodInsnNode startMobs = uniqueCall(enable, "com/example/duneterrain/PlanetMobs", "start", "(" + PLUGIN + ")V");
            if (!(startMobs.getPrevious() instanceof VarInsnNode self) || self.getOpcode() != Opcodes.ALOAD || self.var != 0)
                throw new IllegalArgumentException("Unexpected retained Terrain startup anchor");
            var injection = new InsnList();
            injection.add(new VarInsnNode(Opcodes.ALOAD, 0));
            injection.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "com/example/duneterrain/SeaSaltDeposits", "start", "(" + PLUGIN + ")V", false));
            enable.instructions.insertBefore(self, injection);
        } else throw new IllegalArgumentException("Unexpected graft class " + retained.name);

        var writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        retained.accept(writer);
        Files.write(Path.of(args[2]), writer.toByteArray());
    }

    private static void replace(ClassNode retained, ClassNode donor, String name, String descriptor) {
        var before = method(retained, name, descriptor);
        var after = method(donor, name, descriptor);
        if (before.access != after.access) throw new IllegalArgumentException("Retained method contract changed: " + name);
        retained.methods.set(retained.methods.indexOf(before), after);
    }

    private static MethodInsnNode uniqueCall(MethodNode method, String owner, String name, String descriptor) {
        MethodInsnNode result = null;
        for (var instruction : method.instructions) {
            if (!(instruction instanceof MethodInsnNode call) || !call.owner.equals(owner)
                || !call.name.equals(name) || !call.desc.equals(descriptor)) continue;
            if (result != null) throw new IllegalArgumentException("Duplicate anchor " + owner + "." + name);
            result = call;
        }
        if (result == null) throw new IllegalArgumentException("Missing anchor " + owner + "." + name);
        return result;
    }

    private static MethodNode method(ClassNode cls, String name, String descriptor) {
        return cls.methods.stream().filter(m -> m.name.equals(name) && m.desc.equals(descriptor)).findFirst().orElseThrow();
    }

    private static ClassNode parse(ClassReader reader) {
        var node = new ClassNode();
        reader.accept(node, 0);
        return node;
    }
}
