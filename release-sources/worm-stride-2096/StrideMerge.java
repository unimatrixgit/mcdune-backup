import java.nio.file.*;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import static java.lang.constant.ConstantDescs.*;
class StrideMerge {
 static final ClassDesc STRIDE=ClassDesc.of("com.example.dunerealms.WormStride");
 static final ClassDesc GHAST=ClassDesc.of("org.bukkit.entity.HappyGhast");
 public static void main(String[] args) throws Exception {
  var cf=ClassFile.of();
  for(String arg:args){
   var p=Path.of(arg);
   var c=cf.parse(p);
   var owner=c.thisClass().asSymbol();
   boolean wild=arg.endsWith("SandwormMobs.class");
   boolean rig=arg.endsWith("$Rig.class");
   String target=wild?"link":rig?"<init>":"tick";
   int[] hits={0};
   byte[] out=cf.transformClass(c,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString(target),(b,e)->{
    if(wild && e instanceof InvokeInstruction i && i.name().equalsString("getPersistentDataContainer") && hits[0]==0){
     b.aload(2).aload(0).getfield(owner,"plugin",ClassDesc.of("com.example.dunerealms.DuneCore"))
      .invokestatic(STRIDE,"wild",MethodTypeDesc.of(CD_void,ClassDesc.of("org.bukkit.entity.Husk"),ClassDesc.of("org.bukkit.plugin.Plugin")));
     hits[0]++;
    }
    if(rig && e instanceof ReturnInstruction){
     b.aload(2).invokestatic(STRIDE,"tame",MethodTypeDesc.of(CD_void,GHAST));
     hits[0]++;
    }
    if(!wild && !rig && e instanceof InvokeInstruction i && i.name().equalsString("getHighestBlockYAt") && i.type().equalsString("(II)I")){
     b.aload(4).invokestatic(STRIDE,"floor",MethodTypeDesc.of(CD_int,ClassDesc.of("org.bukkit.World"),CD_int,CD_int,GHAST));
     hits[0]++;return;
    }
    b.with(e);
   }));
   if(hits[0]!=1)throw new AssertionError(arg);
   Files.write(p,out);
  }
 }
}
