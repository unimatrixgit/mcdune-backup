import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

public final class MachineBoundaryVerifier {
    private static final String PKG="com/example/dunerealms/";
    private static final Set<String> FAMILY=Set.of("MachineController","MachineHome","MachineHomeArtwork","MachineRig","MachineSupplies");

    private final Map<String,ClassNode> classes=new HashMap<>();
    private final Set<String> problems=new TreeSet<>();
    private int edges;

    private static boolean family(String name) {
        return name!=null&&name.startsWith(PKG)&&FAMILY.contains(name.substring(PKG.length()).split("\\$",2)[0]);
    }

    private void type(String from, Type type) {
        if(type.getSort()==Type.ARRAY) type(from,type.getElementType());
        else if(type.getSort()==Type.OBJECT) classRef(from,type.getInternalName());
        else if(type.getSort()==Type.METHOD) {
            type(from,type.getReturnType());
            for(var param:type.getArgumentTypes()) type(from,param);
        }
    }

    private void classRef(String from,String name) {
        if(name==null) return;
        if(name.startsWith("[")) {type(from,Type.getType(name));return;}
        if(!family(from)&&!family(name)) return;
        if(name.startsWith(PKG)) {
            edges++;
            if(!classes.containsKey(name)) problems.add(from+" -> absent "+name);
        }
    }

    private void member(String from,String owner,String name,String desc,boolean method) {
        classRef(from,owner);
        type(from,method?Type.getMethodType(desc):Type.getType(desc));
        if(!family(owner)) return;
        var target=classes.get(owner);
        if(target==null) return;
        if(method && Set.of("hashCode()I","toString()Ljava/lang/String;","equals(Ljava/lang/Object;)Z").contains(name+desc)
            && !target.superName.startsWith(PKG)) return;
        for(var cursor=target;cursor!=null;cursor=name.equals("<init>")?null:classes.get(cursor.superName)) {
            if(method && cursor.methods.stream().anyMatch(m->m.name.equals(name)&&m.desc.equals(desc))) return;
            if(!method && cursor.fields.stream().anyMatch(f->f.name.equals(name)&&f.desc.equals(desc))) return;
        }
        problems.add(from+" -> missing member "+owner+"."+name+desc);
    }

    private void constant(String from,Object c) {
        if(c instanceof Type t) type(from,t);
        else if(c instanceof Handle h) member(from,h.getOwner(),h.getName(),h.getDesc(),h.getTag()>=Opcodes.H_INVOKEVIRTUAL);
        else if(c instanceof ConstantDynamic cd) {
            type(from,Type.getType(cd.getDescriptor()));
            constant(from,cd.getBootstrapMethod());
            for(int i=0;i<cd.getBootstrapMethodArgumentCount();i++)constant(from,cd.getBootstrapMethodArgument(i));
        }
    }

    private void verify(Path jar,boolean enabled) throws Exception {
        try(var zip=new ZipFile(jar.toFile())) {
            for(var entry:Collections.list(zip.entries())) {
                if(!entry.getName().startsWith(PKG)||!entry.getName().endsWith(".class"))continue;
                try(var in=zip.getInputStream(entry)) {
                    var n=new ClassNode();
                    new ClassReader(in.readAllBytes()).accept(n,ClassReader.SKIP_DEBUG|ClassReader.SKIP_FRAMES);
                    if(classes.put(n.name,n)!=null) throw new IllegalStateException("Duplicate class "+n.name);
                }
            }
        }
        var actual=classes.keySet().stream().filter(MachineBoundaryVerifier::family).toList();
        if(!enabled&&!actual.isEmpty()) throw new IllegalStateException("Unexpected retained spice-machine family "+actual);
        if(enabled&&!FAMILY.stream().allMatch(name->classes.containsKey(PKG+name))) throw new IllegalStateException("Incomplete machine family");
        for(var n:classes.values()) {
            classRef(n.name,n.superName);
            for(String iface:n.interfaces)classRef(n.name,iface);
            for(var f:n.fields) type(n.name,Type.getType(f.desc));
            for(var m:n.methods) {
                type(n.name,Type.getMethodType(m.desc));
                for(var i:m.instructions) {
                    if(i instanceof FieldInsnNode f) member(n.name,f.owner,f.name,f.desc,false);
                    else if(i instanceof MethodInsnNode c) member(n.name,c.owner,c.name,c.desc,true);
                    else if(i instanceof TypeInsnNode t) classRef(n.name,t.desc);
                    else if(i instanceof MultiANewArrayInsnNode x) type(n.name,Type.getType(x.desc));
                    else if(i instanceof LdcInsnNode l) constant(n.name,l.cst);
                    else if(i instanceof InvokeDynamicInsnNode d) {
                        type(n.name,Type.getMethodType(d.desc)); constant(n.name,d.bsm);
                        for(var arg:d.bsmArgs) constant(n.name,arg);
                    }
                }
            }
        }
        if(!problems.isEmpty()) throw new IllegalStateException(String.join("\n",problems));
        System.out.println("Machine family classes="+actual.size()+"; checked class edges="+edges+"; linkage passed");
    }
    public static void main(String[] args) throws Exception {
        new MachineBoundaryVerifier().verify(Path.of(args[0]),Boolean.parseBoolean(args[1]));
    }
}
