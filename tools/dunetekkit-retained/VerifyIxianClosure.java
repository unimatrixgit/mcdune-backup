import java.util.*;
import java.util.jar.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

final class VerifyIxianClosure {
    private static final String PKG="com/example/dunerealms/";
    private static final String WORKER=PKG+"IxianFarmWorker";
    private static final String JOURNAL=PKG+"IxianFarmJournal";
    private static final String PROTECTION=PKG+"MachineProtection";

    public static void main(String[] args) throws Exception {
        try(var base=new JarFile(args[0]);var candidate=new JarFile(args[1]);var donor=new JarFile(args[2])){
            for(String part:List.of(PROTECTION,PROTECTION+"$Edit",PKG+"IxianChunkSave"))
                if(!Arrays.equals(bytes(base,part),bytes(candidate,part))) throw new IllegalStateException("Live protection/save hook changed: "+part);
            var expected=new HashMap<String,ClassNode>();
            for(var entry:Collections.list(candidate.entries())) {
                String name=entry.getName();
                if(!name.endsWith(".class") || !(name.startsWith(WORKER)||name.startsWith(JOURNAL))
                    || name.equals(WORKER+"$1.class")) continue;
                var node=read(candidate,name.substring(0,name.length()-6));
                expected.put(node.name,node);
            }
            if(expected.size()!=9 || expected.containsKey(WORKER+"$Fuel")) throw new IllegalStateException("Unexpected journal/worker closure: "+expected.keySet());
            for(var item:expected.entrySet()) {
                var wanted=read(donor,item.getKey());
                var staged=index(item.getValue());
                var source=index(wanted);
                if(!staged.keySet().equals(source.keySet())) throw new IllegalStateException("Staged ABI differs from donor: "+item.getKey());
                for(var entry:source.entrySet()) if(!Arrays.equals(image(staged.get(entry.getKey())),image(entry.getValue())))
                    throw new IllegalStateException("Staged body differs from donor: "+item.getKey()+"."+entry.getKey());
            }

            for(var entry:Collections.list(candidate.entries())) {
                String name=entry.getName();
                if(!name.endsWith(".class") || name.equals(WORKER+"$1.class")) continue;
                try(var in=candidate.getInputStream(entry)){
                    byte[] data=in.readAllBytes();
                    String pool=new String(data,java.nio.charset.StandardCharsets.ISO_8859_1);
                    if(!pool.contains(WORKER)&&!pool.contains(JOURNAL)) continue;
                    validateLinks(parse(data), expected);
                }
            }

            var before=read(base,WORKER);
            var after=expected.get(WORKER);
            var oldMethods=index(before);
            var newMethods=index(after);
            int guards=0;
            for(var entry:oldMethods.entrySet()){
                MethodNode old=entry.getValue();
                if((old.access&Opcodes.ACC_PRIVATE)==0 && !newMethods.containsKey(entry.getKey()))
                    throw new IllegalStateException("Lost live entry point: "+entry.getKey());
                if (old.name.startsWith("protected")||old.name.startsWith("lambda$protected")) {
                    var changed=newMethods.get(entry.getKey());
                    if (changed==null||!Arrays.equals(image(old),image(changed)))
                        throw new IllegalStateException("Changed live journal guard: "+entry.getKey());
                    guards++;
                }
            }
            if(guards<15) throw new IllegalStateException("Incomplete verification of live receipt guards");
            var oldJournal=index(read(base,JOURNAL));
            var newJournal=index(expected.get(JOURNAL));
            for(var key:oldJournal.keySet()) if(key.startsWith("protects(")||key.startsWith("lambda$protects")||key.startsWith("write(")){
                if(!Arrays.equals(image(oldJournal.get(key)),image(newJournal.get(key))))
                    throw new IllegalStateException("Changed live protection or receipt serialization: "+key);
            }
            System.out.printf("Verified %d classes, %d unchanged receipt safeguards, original protection/save classes, and worker/journal linkage%n",expected.size(),guards);
        }
    }

    private static ClassNode read(JarFile jar,String name) throws Exception { return parse(bytes(jar,name)); }
    private static byte[] bytes(JarFile jar,String name)throws Exception {
        var entry=jar.getJarEntry(name+".class");
        if(entry==null) throw new IllegalStateException("Missing "+name);
        try(var in=jar.getInputStream(entry)){return in.readAllBytes();}
    }
    private static ClassNode parse(byte[] data){
        var node=new ClassNode();
        new ClassReader(data).accept(node,ClassReader.SKIP_DEBUG);
        return node;
    }
    private static Map<String,MethodNode> index(ClassNode node){
        var result=new HashMap<String,MethodNode>();
        for(var m:node.methods) if(result.put(canonical(m.name)+m.desc,m)!=null)
            throw new IllegalStateException("Ambiguous lambda footprint "+m.name+m.desc);
        return result;
    }
    private static String canonical(String name){
        if(!name.startsWith("lambda$protected")&&!name.startsWith("lambda$protects")) return name;
        return name.substring(0,name.lastIndexOf((char)36)+1)+"id";
    }
    private static byte[] image(MethodNode method){
        var writer=new ClassWriter(0);
        writer.visit(Opcodes.V21,0,"Probe",null,"java/lang/Object",null);
        var dest=writer.visitMethod(method.access,canonical(method.name),method.desc,method.signature,
            method.exceptions==null?null:method.exceptions.toArray(String[]::new));
        method.accept(new MethodVisitor(Opcodes.ASM9,dest){
            @Override public void visitInvokeDynamicInsn(String name,String descriptor,Handle bootstrap,Object... args){
                var normalized=args.clone();
                for(int i=0;i<normalized.length;i++) if(normalized[i] instanceof Handle h)
                    normalized[i]=new Handle(h.getTag(),h.getOwner(),canonical(h.getName()),h.getDesc(),h.isInterface());
                super.visitInvokeDynamicInsn(name,descriptor,bootstrap,normalized);
            }
        });
        writer.visitEnd();
        return writer.toByteArray();
    }
    private static void validateLinks(ClassNode node,Map<String,ClassNode> expected){
        for(var method:node.methods) for(var insn:method.instructions){
            if(insn instanceof MethodInsnNode m) target(expected,node.name,m.owner,m.name,m.desc,false);
            if(insn instanceof FieldInsnNode f) target(expected,node.name,f.owner,f.name,f.desc,true);
            if(insn instanceof InvokeDynamicInsnNode dyn) for(var arg:dyn.bsmArgs) if(arg instanceof Handle h)
                target(expected,node.name,h.getOwner(),h.getName(),h.getDesc(),h.getTag()<=Opcodes.H_PUTSTATIC);
        }
    }
    private static void target(Map<String,ClassNode> expected,String referring,String owner,String name,String descriptor,boolean field){
        if(owner.equals(WORKER+"$1")) throw new IllegalStateException("Active reference to retired compiler class by "+referring);
        var c=expected.get(owner);
        if(c==null)return;
        if(!field && "java/lang/Enum".equals(c.superName) &&
            (name.equals("ordinal") && descriptor.equals("()I") || name.equals("name") && descriptor.equals("()Ljava/lang/String;"))) return;
        boolean present=field?c.fields.stream().anyMatch(f->f.name.equals(name)&&f.desc.equals(descriptor)):
            c.methods.stream().anyMatch(m->m.name.equals(name)&&m.desc.equals(descriptor));
        if(!present) throw new IllegalStateException("Broken Ixian reference in "+referring+": "+owner+"."+name+descriptor);
    }
}
