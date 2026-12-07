import java.nio.file.*;
import java.util.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import org.objectweb.asm.commons.*;
public final class SalusaPortalDryMerge {
 static MethodNode exact(ClassNode n,String key){return n.methods.stream().filter(m->(m.name+m.desc).equals(key)).findFirst().orElseThrow();}
 static byte[] image(MethodNode m){ClassWriter w=new ClassWriter(0);w.visit(Opcodes.V21,0,"Image",null,"java/lang/Object",null);m.accept(w);w.visitEnd();return w.toByteArray();}
 public static void main(String[] a)throws Exception{
  ClassNode old=new ClassNode(),donor=new ClassNode();new ClassReader(Files.readAllBytes(Path.of(a[1]))).accept(old,0);new ClassReader(Files.readAllBytes(Path.of(a[2]))).accept(donor,0);
  Set<String> keys;
  if(a[0].equals("ecology")) keys=Set.of("makersSpiceMaterial()Lorg/bukkit/Material;");
  else if(a[0].equals("models")){keys=new HashSet<>();keys.add("removed(Lcom/destroystokyo/paper/event/entity/EntityRemoveFromWorldEvent;)V");for(MethodNode m:donor.methods)if(m.name.startsWith("lambda$removed$"))keys.add(m.name+m.desc);if(keys.size()!=2)throw new IllegalStateException("Removal callback scope");}
  else throw new IllegalArgumentException("scope");
  Map<String,byte[]> saved=new HashMap<>();for(MethodNode m:old.methods)if(!keys.contains(m.name+m.desc))saved.put(m.name+m.desc,image(m));
  Map<String,String> names=new HashMap<>();for(String n:List.of("WormEcology","WormWorldProfile","SandwormMobs","WormMakerModels"))names.put("com/example/dunerealms/"+n,"com/example/dunerealms/SalusaV2"+n);
  for(String key:keys){MethodNode from=exact(donor,key);MethodNode to=new MethodNode(from.access,from.name,from.desc,from.signature,from.exceptions.toArray(String[]::new));from.accept(new MethodRemapper(to,new SimpleRemapper(names)));old.methods.removeIf(m->(m.name+m.desc).equals(key));old.methods.add(to);}
  for(MethodNode m:old.methods)if(saved.containsKey(m.name+m.desc)&&!Arrays.equals(saved.get(m.name+m.desc),image(m)))throw new IllegalStateException("Unrelated method drift");
  ClassWriter w=new ClassWriter(0);old.accept(w);Files.write(Path.of(a[3]),w.toByteArray());
 }
}
