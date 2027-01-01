import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/** Resolves actual instruction and method-handle targets without loading plugins. */
public final class RetainedAbiCheck {
 static Map<String,ClassNode> classes=new HashMap<>();static ClassLoader external;static List<String> problems=new ArrayList<>();static int checks;
 static ClassNode read(byte[] raw){var n=new ClassNode();new ClassReader(raw).accept(n,ClassReader.SKIP_DEBUG);return n;}
 static ClassNode find(String owner){
  if(classes.containsKey(owner))return classes.get(owner);
  try(var stream=external.getResourceAsStream(owner+".class")){if(stream!=null){var n=read(stream.readAllBytes());classes.put(owner,n);return n;}}
  catch(Exception ignored){}return null;
 }
 record Member(String owner,int access){}
 static Member resolve(String owner,String name,String desc,boolean field,Set<String> seen){
  if(owner==null||!seen.add(owner))return null;var c=find(owner);if(c==null)return null;
  if(field){for(var f:c.fields)if(f.name.equals(name)&&f.desc.equals(desc))return new Member(owner,f.access);}
  else{for(var m:c.methods)if(m.name.equals(name)&&m.desc.equals(desc))return new Member(owner,m.access);}
  if(!name.equals("<init>")){
   var m=resolve(c.superName,name,desc,field,seen);if(m!=null)return m;
   for(var parent:c.interfaces){m=resolve(parent,name,desc,field,seen);if(m!=null)return m;}
  }return null;
 }
 static boolean internal(String owner){return owner.startsWith("com/example/dunerealms/")||owner.startsWith("com/dunerealms/jarvis/")||owner.startsWith("com/dunerealms/gui/");}
 static String nest(String name){var c=find(name);return c==null?name:c.nestHostClass==null?c.name:c.nestHostClass;}
 static void target(String caller,String owner,String name,String desc,boolean field){
  if(!internal(owner))return;checks++;
  var member=resolve(owner,name,desc,field,new HashSet<>());
  if(member==null){problems.add(caller+" -> UNRESOLVED "+owner+"."+name+desc);return;}
  if((member.access&Opcodes.ACC_PRIVATE)!=0&&!caller.equals(member.owner)&&!nest(caller).equals(nest(member.owner)))problems.add(caller+" -> PRIVATE "+member.owner+"."+name+desc);
 }
 static void constant(String caller,Object c){
  if(c instanceof Handle h)target(caller,h.getOwner(),h.getName(),h.getDesc(),h.getTag()<=Opcodes.H_PUTSTATIC);
  if(c instanceof ConstantDynamic d){constant(caller,d.getBootstrapMethod());for(int i=0;i<d.getBootstrapMethodArgumentCount();i++)constant(caller,d.getBootstrapMethodArgument(i));}
 }
 public static void main(String[] args)throws Exception{
  if(args.length!=3)throw new IllegalArgumentException("candidate.jar comma-separated-changed-and-added-class-paths libraries-path-list-file");
  var urls=new ArrayList<URL>();for(var p:Files.readAllLines(Path.of(args[2])))if(!p.isBlank())urls.add(Path.of(p).toUri().toURL());
  external=new URLClassLoader(urls.toArray(URL[]::new),ClassLoader.getPlatformClassLoader());
  try(var z=new ZipFile(args[0])){var items=z.entries();while(items.hasMoreElements()){var e=items.nextElement();if(e.getName().endsWith(".class")&&!e.getName().startsWith("META-INF/versions/"))classes.put(e.getName().substring(0,e.getName().length()-6),read(z.getInputStream(e).readAllBytes()));}}
  for(String entry:args[1].split(",")){
   if(!entry.endsWith(".class"))continue;String caller=entry.substring(0,entry.length()-6);var c=classes.get(caller);if(c==null)throw new IllegalStateException("Missing selected class");
   for(var m:c.methods)for(var i:m.instructions){
    if(i instanceof MethodInsnNode n)target(caller,n.owner,n.name,n.desc,false);
    else if(i instanceof FieldInsnNode n)target(caller,n.owner,n.name,n.desc,true);
    else if(i instanceof InvokeDynamicInsnNode n){constant(caller,n.bsm);for(var v:n.bsmArgs)constant(caller,v);}
    else if(i instanceof LdcInsnNode n)constant(caller,n.cst);
   }
  }
  for(var p:problems)System.out.println(p);System.out.println("Resolved internal references: "+checks+"; problems: "+problems.size());if(!problems.isEmpty())System.exit(1);
 }
}
