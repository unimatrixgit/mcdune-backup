import java.nio.file.*;import java.util.*;import org.objectweb.asm.*;import org.objectweb.asm.tree.*;
public final class FoodWorkshopsMerge {
 static byte[] image(MethodNode m){ClassWriter w=new ClassWriter(0);w.visit(Opcodes.V21,0,"Image",null,"java/lang/Object",null);m.accept(w);w.visitEnd();return w.toByteArray();}
 static boolean selected(String kind,MethodNode m){if(kind.equals("fuel"))return m.name.equals("fuel")&&m.desc.equals("(Lorg/bukkit/event/inventory/FurnaceBurnEvent;)V");return kind.equals("cooking")?m.name.equals("<init>")||m.name.equals("start")||m.name.equals("recipes"):m.name.equals("render")||m.name.equals("unload")||m.name.startsWith("lambda$render$")||m.name.startsWith("lambda$unload$");}
 public static void main(String[] args)throws Exception{
  ClassNode old=new ClassNode(),donor=new ClassNode();new ClassReader(Files.readAllBytes(Path.of(args[1]))).accept(old,0);new ClassReader(Files.readAllBytes(Path.of(args[2]))).accept(donor,0);
  if(!old.name.equals(donor.name))throw new IllegalArgumentException("Wrong native class");
  Map<String,byte[]> saved=new HashMap<>();for(MethodNode m:old.methods)if(!selected(args[0],m))saved.put(m.name+m.desc,image(m));
  int before=(int)old.methods.stream().filter(m->selected(args[0],m)).count();int after=(int)donor.methods.stream().filter(m->selected(args[0],m)).count();
  if(args[0].equals("fuel")?(before!=1||after!=1):args[0].equals("cooking")?(before!=3||after!=3):(before<4||after<4))throw new IllegalArgumentException("Method scope drift");
  old.methods.removeIf(m->selected(args[0],m));for(MethodNode m:donor.methods)if(selected(args[0],m))old.methods.add(m);
  for(MethodNode m:old.methods)if(saved.containsKey(m.name+m.desc)&&!Arrays.equals(saved.get(m.name+m.desc),image(m)))throw new IllegalStateException("Unrelated native method drift");
  ClassWriter writer=new ClassWriter(0);old.accept(writer);Files.write(Path.of(args[3]),writer.toByteArray());
 }
}
