import java.lang.invoke.*;
import java.util.Arrays;
import org.bukkit.entity.Player;

public final class VerifyTravelBytecode {
 public static void main(String[] args) throws Throwable {
  for(String name : args) {
   var type=Class.forName("com.dunerealms.gui."+name,false,VerifyTravelBytecode.class.getClassLoader());
   var helpers=Arrays.stream(type.getDeclaredMethods()).filter(m->m.getName().startsWith("dunetekkit$")).toList();
   int expected=name.equals("DuneGUI")?3:2;
   if(helpers.size()!=expected)throw new IllegalStateException(name+helpers.toString());
   var lookup=MethodHandles.privateLookupIn(type,MethodHandles.lookup());
   for(var method:helpers) {
    if(!method.isSynthetic()||!java.lang.reflect.Modifier.isPrivate(method.getModifiers()))throw new IllegalStateException(method.toString());
    lookup.unreflect(method);
   }
   var run=MethodType.methodType(void.class);
   var callback=lookup.findVirtual(type,"dunetekkit$worldTravelCallback",MethodType.methodType(void.class,Player.class));
   var factory=LambdaMetafactory.metafactory(lookup,"run",MethodType.methodType(Runnable.class,type,Player.class),run,callback,run);
   if(!(factory.getTarget().invokeWithArguments((Object)null,null) instanceof Runnable)) throw new IllegalStateException(name+" lambda linkage");
   System.out.println("Verified "+type.getName()+" with "+helpers.size()+" private helpers and travel callback linkage");
  }
 }
}
