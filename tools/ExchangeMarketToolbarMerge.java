import java.nio.file.Files;
import java.nio.file.Path;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

class ExchangeMarketToolbarMerge {
    private static final String CLASS = "com/dunerealms/menus/SuppliedDocument";
    private static final String DESCRIPTOR = "(Lcom/dunerealms/menus/Card;)Z";

    public static void main(String[] args) throws Exception {
        if (args.length != 3) throw new IllegalArgumentException("Expected retained, donor and output classes");
        var retainedReader = new ClassReader(Files.readAllBytes(Path.of(args[0])));
        ClassNode retained = parse(retainedReader);
        ClassNode donor = parse(new ClassReader(Files.readAllBytes(Path.of(args[1]))));
        if (!CLASS.equals(retained.name) || !CLASS.equals(donor.name)) {
            throw new IllegalArgumentException("Unexpected toolbar class");
        }
        retained.methods.set(retained.methods.indexOf(toolbar(retained)), toolbar(donor));
        var writer = new ClassWriter(retainedReader, 0);
        retained.accept(writer);
        Files.write(Path.of(args[2]), writer.toByteArray());
    }

    private static MethodNode toolbar(ClassNode node) {
        return node.methods.stream().filter(m -> m.name.equals("marketTool") && m.desc.equals(DESCRIPTOR))
            .findFirst().orElseThrow(() -> new IllegalArgumentException("Missing exact market toolbar method"));
    }

    private static ClassNode parse(ClassReader reader) {
        var node = new ClassNode();
        reader.accept(node, 0);
        return node;
    }
}
