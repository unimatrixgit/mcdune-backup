import java.nio.file.*;
import java.util.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/** Changes only the final native spice producer's mark method in a retained Terrain class. */
public final class MachineDepositMerge {
 private static final String TYPE="com/example/duneterrain/SpiceDepositProvenance";
 private static final String DESC="(Lorg/bukkit/block/BlockState;)Z";
 private static void require(boolean value,String reason){if(!value)throw new IllegalArgumentException(reason);}
 private static ClassNode read(byte[] b){var c=new ClassNode();new ClassReader(b).accept(c,0);return c;}
 private static MethodNode mark(ClassNode c){return c.methods.stream().filter(m->m.name.equals("mark")&&m.desc.equals(DESC)).findFirst().orElseThrow();}
 private static byte[] canonical(MethodNode m){var c=new ClassNode();c.version=Opcodes.V21;c.access=Opcodes.ACC_PUBLIC;c.name="MethodImage";c.superName="java/lang/Object";c.methods.add(m);var w=new ClassWriter(0);c.accept(w);return w.toByteArray();}
 public static void main(String[] args)throws Exception{
  require(args.length==3,"Expected retained.class donor.class output.class");byte[] old=Files.readAllBytes(Path.of(args[0]));var reader=new ClassReader(old);var retained=read(old);var donor=read(Files.readAllBytes(Path.of(args[1])));
  require(retained.name.equals(TYPE)&&donor.name.equals(TYPE),"Unexpected class identity");
  var a=mark(retained);var b=mark(donor);require(a.access==b.access,"Method access changed");
  long generation=0,random=0,strings=0;
  for(var i=b.instructions.getFirst();i!=null;i=i.getNext()){
   if(i instanceof LdcInsnNode x&&"machine_deposit_generation".equals(x.cst))generation++;
   if(i instanceof MethodInsnNode x&&x.owner.equals("java/util/UUID")&&x.name.equals("randomUUID")&&x.desc.equals("()Ljava/util/UUID;"))random++;
   if(i instanceof FieldInsnNode x&&x.owner.equals("org/bukkit/persistence/PersistentDataType")&&x.name.equals("STRING"))strings++;
  }
  require(generation==1&&random==1&&strings==1,"Donor generation contract differs");
  for(var i=a.instructions.getFirst();i!=null;i=i.getNext())if(i instanceof LdcInsnNode x)require(!"machine_deposit_generation".equals(x.cst),"Retained method already upgraded");
  Map<String,byte[]> untouched=new LinkedHashMap<>();for(var m:retained.methods)if(m!=a)untouched.put(m.name+m.desc,canonical(m));
  retained.methods.set(retained.methods.indexOf(a),b);var writer=new ClassWriter(reader,0);retained.accept(writer);byte[] result=writer.toByteArray();var after=read(result);
  require(after.methods.size()==retained.methods.size(),"Method count changed");
  for(var m:after.methods)if(!(m.name.equals("mark")&&m.desc.equals(DESC)))require(Arrays.equals(untouched.get(m.name+m.desc),canonical(m)),"Unrelated method changed: "+m.name+m.desc);
  Files.write(Path.of(args[2]),result);
 }
}
