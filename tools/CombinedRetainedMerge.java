import java.nio.file.*;
import java.util.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/** Fail-closed method/field transplant; never replace the retained class wholesale. */
public final class CombinedRetainedMerge {
 static ClassNode read(byte[] raw,boolean debug){var n=new ClassNode();new ClassReader(raw).accept(n,debug?0:ClassReader.SKIP_DEBUG);return n;}
 static String key(MethodNode n){return n.name+n.desc;}
 static String key(FieldNode n){return n.name+":"+n.desc;}
 static byte[] image(MethodNode method){
  var w=new ClassWriter(0);w.visit(Opcodes.V21,0,"Image",null,"java/lang/Object",null);method.accept(w);w.visitEnd();
  var clean=read(w.toByteArray(),false);var normalized=new ClassWriter(0);
  normalized.visit(Opcodes.V21,0,"Image",null,"java/lang/Object",null);clean.methods.getFirst().accept(normalized);normalized.visitEnd();return normalized.toByteArray();
 }
 static byte[] image(FieldNode field){var w=new ClassWriter(0);w.visit(Opcodes.V21,0,"Image",null,"java/lang/Object",null);field.accept(w);w.visitEnd();return w.toByteArray();}
 static <T> Map<String,T> indexed(List<T> values,java.util.function.Function<T,String> key){
  var result=new LinkedHashMap<String,T>();for(var v:values)if(result.put(key.apply(v),v)!=null)throw new IllegalStateException("Duplicate member");return result;
 }
 static <T> void splice(List<T> actual,List<T> before,List<T> after,java.util.function.Function<T,String> key,java.util.function.Function<T,byte[]> image){
  var old=indexed(before,key);var donor=indexed(after,key);var live=indexed(actual,key);
  var keys=new TreeSet<>(old.keySet());keys.addAll(donor.keySet());
  for(var name:keys){var a=old.get(name);var b=donor.get(name);var c=live.get(name);
   if(a!=null&&b!=null&&Arrays.equals(image.apply(a),image.apply(b)))continue;
   if(c!=null&&b!=null&&Arrays.equals(image.apply(c),image.apply(b)))continue;
   if(a==null&&c!=null||a!=null&&(c==null||!Arrays.equals(image.apply(a),image.apply(c))))throw new IllegalStateException("Retained source-preimage drift: "+name);
   if(c!=null)actual.remove(c);if(b!=null)actual.add(b);
   System.out.println("member "+name);
  }
 }
 static MethodNode method(ClassNode n,String name,String desc){return n.methods.stream().filter(m->m.name.equals(name)&&m.desc.equals(desc)).findFirst().orElseThrow();}
 static <T> void audit(List<T> actual,List<T> before,List<T> after,java.util.function.Function<T,String> key,java.util.function.Function<T,byte[]> image){
  var old=indexed(before,key);var donor=indexed(after,key);var live=indexed(actual,key);var keys=new TreeSet<>(old.keySet());keys.addAll(donor.keySet());
  for(var name:keys){var a=old.get(name);var b=donor.get(name);var c=live.get(name);
   if(a!=null&&b!=null&&Arrays.equals(image.apply(a),image.apply(b)))continue;
   String state=c==null?(a==null?"new":"MISSING"):b!=null&&Arrays.equals(image.apply(c),image.apply(b))?"already-after":a!=null&&Arrays.equals(image.apply(c),image.apply(a))?"exact-before":"MISMATCH";
   System.out.println(state+" "+name);
  }
 }
 static MethodInsnNode call(MethodNode m,String owner,String name){
  var found=Arrays.stream(m.instructions.toArray()).filter(i->i instanceof MethodInsnNode c&&c.owner.equals(owner)&&c.name.equals(name)).toList();
  if(found.size()!=1)throw new IllegalStateException("Expected exactly one lifecycle anchor: "+name);return (MethodInsnNode)found.getFirst();
 }
 static void lifecycle(ClassNode actual,ClassNode donor){
  String pkg="com/example/dunerealms/",core=pkg+"DuneCore",worker=pkg+"IxianFarmWorker";
  if(!actual.name.equals(core))throw new IllegalArgumentException("Not DuneCore");
  call(method(donor,"onEnable","()V"),worker,"startDeferred");
  var enable=method(actual,"onEnable","()V");var disable=method(actual,"onDisable","()V");
  if(Arrays.stream(enable.instructions.toArray()).anyMatch(i->i instanceof MethodInsnNode c&&c.owner.equals(worker)))throw new IllegalStateException("Unexpected existing Ixian bootstrap");
  var machineAnchors=Arrays.stream(enable.instructions.toArray()).filter(i->i instanceof MethodInsnNode c&&c.owner.equals(pkg+"MachineController")&&c.name.equals("startIfConfigured")).toList();
  AbstractInsnNode anchor;
  if(machineAnchors.size()==1)anchor=machineAnchors.getFirst();
  else if(machineAnchors.isEmpty()){
   var logs=Arrays.stream(enable.instructions.toArray()).filter(i->i instanceof LdcInsnNode l&&"DuneCore enabled. Gameplay, faction travel, Arrakis threats, and spice raiders ready.".equals(l.cst)).toList();
   if(logs.size()!=1)throw new IllegalStateException("No unique successful enable log anchor");
   var cursor=logs.getFirst();while(cursor!=null&&!(cursor instanceof MethodInsnNode c&&c.owner.equals(pkg+"HydrationProfiles")&&c.name.equals("start")))cursor=cursor.getNext();
   if(cursor==null)throw new IllegalStateException("Successful hydration tail missing");anchor=cursor;
  }else throw new IllegalStateException("Ambiguous machine startup anchors");
  var extra=new InsnList();
  extra.add(new VarInsnNode(Opcodes.ALOAD,0));extra.add(new MethodInsnNode(Opcodes.INVOKESTATIC,worker,"startDeferred","(L"+core+";)V",false));
  enable.instructions.insert(anchor,extra);enable.maxStack=Math.max(enable.maxStack,1);
  var stop=new InsnList();stop.add(new VarInsnNode(Opcodes.ALOAD,0));stop.add(new MethodInsnNode(Opcodes.INVOKESTATIC,worker,"stop","(L"+core+";)V",false));disable.instructions.insert(stop);disable.maxStack=Math.max(disable.maxStack,1);
 }
 public static void main(String[] args)throws Exception{
  if(args.length!=5)throw new IllegalArgumentException("retained before-donor after-donor output scoped|core");
  var raw=Files.readAllBytes(Path.of(args[0]));var actual=read(raw,true);var before=read(Files.readAllBytes(Path.of(args[1])),true);var after=read(Files.readAllBytes(Path.of(args[2])),true);
  if(!actual.name.equals(before.name)||!before.name.equals(after.name))throw new IllegalStateException("Class identity mismatch");
  if(args[4].equals("switch-consumers")){
   for(var m:actual.methods)if(Arrays.stream(m.instructions.toArray()).anyMatch(i->i instanceof FieldInsnNode f&&f.owner.equals(actual.name+"$1"))){
    var donor=after.methods.stream().filter(d->key(d).equals(key(m))).findFirst().orElseThrow();
    if(!Arrays.equals(image(m),image(donor)))throw new IllegalStateException("Retained switch consumer is not exact donor: "+key(m));
    System.out.println("exact-donor-switch-consumer "+key(m));
   }return;
  }
  if(args[4].equals("audit")){audit(actual.fields,before.fields,after.fields,CombinedRetainedMerge::key,CombinedRetainedMerge::image);audit(actual.methods,before.methods,after.methods,CombinedRetainedMerge::key,CombinedRetainedMerge::image);return;}
  if(args[4].equals("synthetic-table")){
   if((actual.access&Opcodes.ACC_SYNTHETIC)==0||actual.methods.size()!=1||!actual.methods.getFirst().name.equals("<clinit>")||actual.fields.stream().anyMatch(f->!f.desc.equals("[I")))throw new IllegalStateException("Not isolated compiler switch table");
   if(!indexed(actual.fields,CombinedRetainedMerge::key).keySet().equals(indexed(after.fields,CombinedRetainedMerge::key).keySet()))throw new IllegalStateException("Switch field ABI changed");
   actual.methods.set(0,method(after,"<clinit>","()V"));System.out.println("member <clinit>()V");
  }
  else if(args[4].equals("core"))lifecycle(actual,after);
  else if(args[4].equals("scoped")){splice(actual.fields,before.fields,after.fields,CombinedRetainedMerge::key,CombinedRetainedMerge::image);splice(actual.methods,before.methods,after.methods,CombinedRetainedMerge::key,CombinedRetainedMerge::image);}
  else throw new IllegalArgumentException("Unknown mode");
  var writer=new ClassWriter(new ClassReader(raw),0);actual.accept(writer);Files.write(Path.of(args[3]),writer.toByteArray());
 }
}
