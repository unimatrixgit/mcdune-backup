import java.nio.file.*;
import java.util.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/** Changes only the two existing lock-owned profile SQL paths; no persistence implementation is replaced. */
public final class RestTicksMerge {
 private static void require(boolean value,String reason){if(!value)throw new IllegalArgumentException(reason);}
 private static ClassNode read(byte[] b){var c=new ClassNode();new ClassReader(b).accept(c,0);return c;}
 private static byte[] canonical(MethodNode m){var c=new ClassNode();c.version=Opcodes.V21;c.access=Opcodes.ACC_PUBLIC;c.name="MethodImage";c.superName="java/lang/Object";c.methods.add(m);var w=new ClassWriter(0);c.accept(w);return w.toByteArray();}
 private static String writeSql(String sql){
  require(sql.contains("hydration_reserve=? WHERE uuid=?")&&!sql.contains("rest_ticks"),"Unexpected hydration UPDATE");
  return sql.replace("hydration_reserve=? WHERE uuid=?","hydration_reserve=?,rest_ticks=? WHERE uuid=?");
 }
 public static void main(String[] args)throws Exception{
  require(args.length==2,"Expected retained.class output.class");byte[] input=Files.readAllBytes(Path.of(args[0]));var reader=new ClassReader(input);var c=read(input);
  require(c.name.equals("com/example/dunerealms/SharedDatabase"),"Wrong native profile class");
  var originals=new HashMap<String,byte[]>();var touched=new HashSet<String>();int loads=0,writes=0,binds=0;
  for(var m:c.methods){
   String id=m.name+m.desc;originals.put(id,canonical(m));
   if(m.name.equals("loadPlayer"))for(var n:m.instructions.toArray())if(n instanceof LdcInsnNode l&&l.cst instanceof String sql&&sql.startsWith("SELECT faction,inventory")&&sql.contains("session_open,hydration,hydration_reserve FROM dune_players")){
    require(!sql.contains("rest_ticks"),"Profile already upgraded");l.cst=sql.replace("session_open,hydration,hydration_reserve FROM","session_open,hydration,hydration_reserve,rest_ticks FROM");loads++;touched.add(id);
   }
   if(m.name.equals("writePlayer"))for(var n:m.instructions.toArray()){
    if(n instanceof LdcInsnNode l&&l.cst instanceof String sql&&sql.startsWith("UPDATE dune_players SET faction=")){l.cst=writeSql(sql);writes++;touched.add(id);}
    if(n instanceof InvokeDynamicInsnNode indy)for(int i=0;i<indy.bsmArgs.length;i++)if(indy.bsmArgs[i]instanceof String sql&&sql.startsWith("UPDATE dune_players SET faction=")){indy.bsmArgs[i]=writeSql(sql);writes++;touched.add(id);}
    if(n instanceof MethodInsnNode call&&call.owner.equals("com/example/dunerealms/HydrationProfiles")&&call.name.equals("bind")&&call.desc.equals("(Ljava/sql/PreparedStatement;Lorg/bukkit/entity/Player;)V"))binds++;
   }
  }
  require(loads==1&&(writes==1||writes==2)&&binds==1,"Native SQL anchors differ: "+List.of(loads,writes,binds));
  var out=new ClassWriter(reader,0);c.accept(out);byte[] bytes=out.toByteArray();var after=read(bytes);
  require(after.methods.size()==originals.size(),"Method count changed");
  for(var m:after.methods)if(!touched.contains(m.name+m.desc))require(Arrays.equals(originals.get(m.name+m.desc),canonical(m)),"Unrelated profile method changed: "+m.name+m.desc);
  Files.write(Path.of(args[1]),bytes);
 }
}
