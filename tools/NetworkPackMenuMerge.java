import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Set;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

class NetworkPackMenuMerge {
    private static final String PKG = "com/dunerealms/gui/";
    private static final String GUI = PKG + "MCGUIMenus";

    public static void main(String[] args) throws Exception {
        if (args.length != 3) throw new IllegalArgumentException("Expected baseline, donor and output classes");
        var reader = new ClassReader(Files.readAllBytes(Path.of(args[0])));
        var retained = parse(reader);
        var donor = parse(new ClassReader(Files.readAllBytes(Path.of(args[1]))));
        if (!retained.name.equals(donor.name)) throw new IllegalArgumentException("Different classes");
        switch (retained.name) {
            case GUI -> menu(retained, donor);
            case PKG + "MenuPackPolicy" -> {
                copy(retained, donor, "select", 6);
                copy(retained, donor, "serverMatches", 2);
            }
            case PKG + "MenuPackReadiness" -> copy(retained, donor, "proxyVerified", 1);
            default -> throw new IllegalArgumentException("Unexpected retained class");
        }
        var writer = new ClassWriter(reader, 0);
        retained.accept(writer);
        Files.write(Path.of(args[2]), writer.toByteArray());
    }

    private static void menu(ClassNode retained, ClassNode donor) {
        var names = Set.of("proxyPack", "verifiedPackAccess", "verifiedPackLoad", "verifiedPackForget");
        var fields = donor.fields.stream().filter(field -> names.contains(field.name)).toList();
        if (fields.size() != names.size() || retained.fields.stream().anyMatch(field -> names.contains(field.name))) {
            throw new IllegalArgumentException("Unexpected proxy pack fields");
        }
        retained.fields.addAll(fields);
        for (String name : Set.of("connectProxyPack", "proxyPackProof", "proxyPresentationAllowed")) copy(retained, donor, name, -1);
        var setup = retained.methods.stream().filter(method -> method.name.equals("<init>"))
                .flatMap(method -> Arrays.stream(method.instructions.toArray()))
                .filter(instruction -> instruction instanceof FieldInsnNode field && field.getOpcode() == Opcodes.PUTFIELD
                        && field.owner.equals(GUI) && field.name.equals("packHash") && field.desc.equals("[B")).toList();
        if (setup.size() != 1) throw new IllegalArgumentException("Expected one managed pack initialization");
        var constructor = retained.methods.stream().filter(method -> method.instructions.contains(setup.getFirst())).findFirst().orElseThrow();
        var afterPin = new InsnList();
        afterPin.add(new VarInsnNode(Opcodes.ALOAD, 0));
        afterPin.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, GUI, "connectProxyPack", "()V", false));
        constructor.instructions.insert(setup.getFirst(), afterPin);
        for (String guarded : Set.of("configurationJoined", "menuPackStatus")) {
            var method = unique(retained, guarded, 1);
            var code = new InsnList();
            code.add(new VarInsnNode(Opcodes.ALOAD, 0));
            code.add(new FieldInsnNode(Opcodes.GETFIELD, GUI, "proxyPack", "L" + PKG + "ProxyMenuPack;"));
            var resume = new LabelNode();
            code.add(new JumpInsnNode(Opcodes.IFNULL, resume));
            code.add(new InsnNode(Opcodes.RETURN));
            resume(method, code, resume);
        }
        var present = unique(retained, "present", 6);
        var code = new InsnList();
        code.add(new VarInsnNode(Opcodes.ALOAD, 0));
        code.add(new VarInsnNode(Opcodes.ALOAD, 1));
        code.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, GUI, "proxyPresentationAllowed", "(Lorg/bukkit/entity/Player;)Z", false));
        var resumes = new LabelNode();
        code.add(new JumpInsnNode(Opcodes.IFNE, resumes));
        code.add(new InsnNode(Opcodes.ICONST_0));
        code.add(new InsnNode(Opcodes.IRETURN));
        resume(present, code, resumes);
    }

    private static void resume(MethodNode method, InsnList code, LabelNode label) {
        code.add(label);
        code.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        method.instructions.insert(code);
        method.maxStack = Math.max(method.maxStack, 2);
    }

    private static void copy(ClassNode retained, ClassNode donor, String name, int params) {
        var method = unique(donor, name, params);
        retained.methods.removeIf(old -> old.name.equals(name) && old.desc.equals(method.desc));
        retained.methods.add(method);
    }

    private static MethodNode unique(ClassNode node, String name, int params) {
        var matches = node.methods.stream().filter(method -> method.name.equals(name) &&
                (params < 0 || org.objectweb.asm.Type.getArgumentTypes(method.desc).length == params)).toList();
        if (matches.size() != 1) throw new IllegalArgumentException("Unexpected method " + name);
        return matches.getFirst();
    }

    private static ClassNode parse(ClassReader reader) {
        var node = new ClassNode();
        reader.accept(node, 0);
        return node;
    }
}
