import java.nio.file.*;
import java.util.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
public final class FoodRecipeGuardMerge {
 static void require(boolean v,String s){if(!v)throw new IllegalArgumentException(s);}
 static byte[] image(MethodNode m){var c=new ClassNode();c.version=Opcodes.V21;c.access=Opcodes.ACC_PUBLIC;c.name="MethodImage";c.superName="java/lang/Object";c.methods.add(m);var w=new ClassWriter(0);c.accept(w);return w.toByteArray();}
 public static void main(String[] args)throws Exception{
  var reader=new ClassReader(Files.readAllBytes(Path.of(args[0])));var c=new ClassNode();reader.accept(c,0);require(c.name.equals("com/dunerealms/jarvis/RegionalCooking"),"Wrong regional cooking authority");
  var originals=new HashMap<String,byte[]>();int hooks=0;
  for(var m:c.methods){originals.put(m.name+m.desc,image(m));if(m.name.equals("start")&&m.desc.equals("(Lorg/bukkit/plugin/Plugin;Lcom/dunerealms/jarvis/ItemMetadataOverlay;Lcom/dunerealms/jarvis/SurvivalFoodRecipes;)V")){
   for(var n:m.instructions.toArray()){
    if(n instanceof MethodInsnNode call)require(!call.owner.equals("com/dunerealms/jarvis/FoodRecipeGuard"),"Guard already installed");
    if(n.getOpcode()==Opcodes.RETURN){var add=new InsnList();add.add(new VarInsnNode(Opcodes.ALOAD,0));add.add(new MethodInsnNode(Opcodes.INVOKESTATIC,"com/dunerealms/jarvis/FoodRecipeGuard","start","(Lorg/bukkit/plugin/Plugin;)V",false));m.instructions.insertBefore(n,add);hooks++;}
   }
  }}
  require(hooks==1,"Unexpected cooking startup return shape");var w=new ClassWriter(reader,0);c.accept(w);var after=new ClassNode();new ClassReader(w.toByteArray()).accept(after,0);
  require(after.methods.size()==originals.size(),"Method count changed");for(var m:after.methods)if(!m.name.equals("start"))require(Arrays.equals(originals.get(m.name+m.desc),image(m)),"Unrelated cooking authority changed");
  Files.write(Path.of(args[1]),w.toByteArray());
 }
}
