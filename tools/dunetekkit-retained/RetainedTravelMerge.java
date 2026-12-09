import java.nio.file.*;
import java.util.*;
import java.util.function.Predicate;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

public final class RetainedTravelMerge implements Opcodes {
 static final String P="Lorg/bukkit/entity/Player;", S="Ljava/lang/String;", J="Lcom/google/gson/JsonObject;", C="Ljava/util/function/Consumer;";
 static final String O="com/dunerealms/gui/OrganisationMenus", D="com/dunerealms/gui/DuneGUI", B="com/dunerealms/gui/BedrockForms$Choice";
 static final String L="Ljava/util/List;", MAT="Lorg/bukkit/Material;", RUN="Ljava/lang/Runnable;";
 static final String SC="L"+D+"$Screen;", PN="L"+O+"$Panel;";
 static final String[] LABEL={"World Travel","Open Spacing Guild passage"};
 static final String CALLBACK="dunetekkit$worldTravelCallback";

 public static void main(String[] args) throws Exception {
  var reader = new ClassReader(Files.readAllBytes(Path.of(args[0])));
  var cls = new ClassNode();
  reader.accept(cls,0);
  if(cls.name.equals(D)) house(cls);
  else if(cls.name.equals(O)) clan(cls);
  else throw new IllegalStateException(cls.name);
  var writer=new ClassWriter(reader,ClassWriter.COMPUTE_MAXS);
  cls.accept(writer);
  Files.write(Path.of(args[1]),writer.toByteArray());
 }

 static void house(ClassNode c) {
  require(c,"openGuild","("+P+S+")V");
  var select=require(c,"select","("+P+J+S+")V");
  var instructions=real(select);
  int selection=only(instructions,i->method(i,D,"selection","("+J+")"+S));
  int current=local(instructions.get(selection+1),ASTORE);
  int bedrock=only(instructions,i->literal(i,"Personal briefing display"));
  int choiceInit=after(instructions,bedrock,i->method(i,B,"<init>","("+S+S+RUN+")V"));
  int add=choiceInit+1;
  check(method(instructions.get(add),"java/util/List","add","(Ljava/lang/Object;)Z")&&instructions.get(add+1).getOpcode()==POP,"Bedrock action anchor");
  int choiceStart=before(instructions,bedrock,i->i instanceof TypeInsnNode t && t.getOpcode()==NEW && t.desc.equals(B));
  int choiceList=local(instructions.get(choiceStart-1),ALOAD);

  int lever=only(instructions,i->literal(i,"Toggle your personal briefing"));
  int button=after(instructions,lever,i->method(i,D,"button","("+SC+P+"I"+S+S+MAT+RUN+")V"));
  int slot=before(instructions,lever,i->i instanceof IntInsnNode t && t.operand==49);
  check(local(instructions.get(slot-1),ALOAD)==1,"House player slot");
  int screen=local(instructions.get(slot-2),ALOAD);
  check(instructions.stream().noneMatch(i->i instanceof IntInsnNode t&&t.operand==51),"House slot 51 already used");
  inject(select,instructions.get(add+1),false,D,"dunetekkit$houseBedrock","("+S+L+P+")V",current,choiceList,1);
  inject(select,instructions.get(button),false,D,"dunetekkit$houseJava","("+S+SC+P+")V",current,screen,1);

  var bed=helper(c,"dunetekkit$houseBedrock","("+S+L+P+")V");
  var skip=new Label(); bed.visitVarInsn(ALOAD,1); bed.visitJumpInsn(IFNULL,skip);
  bed.visitVarInsn(ALOAD,2); bed.visitTypeInsn(NEW,B); bed.visitInsn(DUP); labels(bed);
  callback(bed,D,3);
  bed.visitMethodInsn(INVOKESPECIAL,B,"<init>","("+S+S+RUN+")V",false);
  bed.visitMethodInsn(INVOKEINTERFACE,"java/util/List","add","(Ljava/lang/Object;)Z",true);
  bed.visitInsn(POP); done(bed,skip);

  var java=helper(c,"dunetekkit$houseJava","("+S+SC+P+")V");
  skip=new Label(); java.visitVarInsn(ALOAD,1); java.visitJumpInsn(IFNULL,skip);
  java.visitVarInsn(ALOAD,0); java.visitVarInsn(ALOAD,2); java.visitVarInsn(ALOAD,3);
  java.visitIntInsn(BIPUSH,51); labels(java); compass(java); callback(java,D,3);
  java.visitMethodInsn(INVOKEVIRTUAL,D,"button","("+SC+P+"I"+S+S+MAT+RUN+")V",false); done(java,skip);

  var action=helper(c,CALLBACK,"("+P+")V");
  action.visitVarInsn(ALOAD,0); action.visitVarInsn(ALOAD,1); action.visitInsn(ACONST_NULL);
  action.visitMethodInsn(INVOKEVIRTUAL,D,"openGuild","("+P+S+")V",false); done(action,null);
 }

 static void clan(ClassNode c) {
  check(c.fields.stream().anyMatch(f->f.name.equals("travel")&&f.desc.equals(C)),"Missing travel callback");
  var choose=require(c,"choose","("+P+J+S+")V");
  var show=require(c,"organisation","("+P+J+S+J+"Ljava/util/UUID;)V");
  clanEntry(choose, "Back",49,true);
  clanEntry(show, "War Transport",51,false);
  var insert=helper(c,"dunetekkit$clanEntry","("+PN+P+S+"I)V");
  var skip=new Label();
  insert.visitLdcInsn("clans"); insert.visitVarInsn(ALOAD,3);
  insert.visitMethodInsn(INVOKEVIRTUAL,"java/lang/String","equals","(Ljava/lang/Object;)Z",false);
  insert.visitJumpInsn(IFEQ,skip); insert.visitVarInsn(ALOAD,0); insert.visitVarInsn(ALOAD,1);
  insert.visitVarInsn(ILOAD,4); labels(insert); compass(insert); callback(insert,O,2);
  insert.visitMethodInsn(INVOKEVIRTUAL,O,"put","("+PN+"I"+S+S+MAT+RUN+")V",false); done(insert,skip);
  var action=helper(c,CALLBACK,"("+P+")V");
  action.visitVarInsn(ALOAD,0); action.visitFieldInsn(GETFIELD,O,"travel",C); action.visitVarInsn(ALOAD,1);
  action.visitMethodInsn(INVOKEINTERFACE,"java/util/function/Consumer","accept","(Ljava/lang/Object;)V",true);
  done(action,null);
 }

 static void clanEntry(MethodNode m,String label,int newSlot,boolean beforeAnchor) {
  var list=real(m);
  int anchor=only(list,i->literal(i,label));
  check(list.get(anchor-1) instanceof IntInsnNode s && s.operand==(beforeAnchor?45:43),"Unexpected clan anchor slot");
  check(local(list.get(anchor-3),ALOAD)==0,"Missing clan receiver");
  int panel=local(list.get(anchor-2),ALOAD);
  check(list.stream().noneMatch(i->i instanceof IntInsnNode t&&t.operand==newSlot),"Clan slot "+newSlot+" already used");
  int call=after(list,anchor,i->method(i,O,"put","("+PN+"I"+S+S+MAT+RUN+")V"));
  var inject=new InsnList();
  inject.add(new VarInsnNode(ALOAD,0)); inject.add(new VarInsnNode(ALOAD,panel));
  inject.add(new VarInsnNode(ALOAD,1)); inject.add(new VarInsnNode(ALOAD,3)); inject.add(new IntInsnNode(BIPUSH,newSlot));
  inject.add(new MethodInsnNode(INVOKESPECIAL,O,"dunetekkit$clanEntry","("+PN+P+S+"I)V",false));
  if(beforeAnchor) m.instructions.insertBefore(list.get(anchor-3),inject);
  else m.instructions.insert(list.get(call),inject);
 }

 static void inject(MethodNode m, AbstractInsnNode anchor, boolean before,String owner,String name,String desc,int... loads) {
  var list=new InsnList(); list.add(new VarInsnNode(ALOAD,0));
  for(int local:loads)list.add(new VarInsnNode(ALOAD,local));
  list.add(new MethodInsnNode(INVOKESPECIAL,owner,name,desc,false));
  if(before)m.instructions.insertBefore(anchor,list);else m.instructions.insert(anchor,list);
 }
 static MethodNode helper(ClassNode c,String name,String desc) {
  check(c.methods.stream().noneMatch(m->m.name.equals(name)), "Existing method "+name);
  var m=new MethodNode(ACC_PRIVATE|ACC_SYNTHETIC,name,desc,null,null); m.visitCode(); c.methods.add(m); return m;
 }
 static void done(MethodNode m, Label skip) {
  if(skip!=null) {m.visitLabel(skip);m.visitFrame(F_SAME,0,null,0,null);}
  m.visitInsn(RETURN);m.visitMaxs(0,0);m.visitEnd();
 }
 static void labels(MethodVisitor m){for(String s:LABEL)m.visitLdcInsn(s);}
 static void compass(MethodVisitor m){m.visitFieldInsn(GETSTATIC,"org/bukkit/Material","COMPASS",MAT);}
 static void callback(MethodVisitor m,String owner,int local){
  m.visitVarInsn(ALOAD,0); m.visitVarInsn(ALOAD,local);
  var factory=new Handle(H_INVOKESTATIC,"java/lang/invoke/LambdaMetafactory","metafactory","(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;",false);
  var handle=new Handle(H_INVOKEVIRTUAL,owner,CALLBACK,"("+P+")V",false);
  m.visitInvokeDynamicInsn("run","(L"+owner+";"+P+")"+RUN,factory,Type.getMethodType("()V"),handle,Type.getMethodType("()V"));
 }
 static boolean method(AbstractInsnNode i,String owner,String name,String desc){return i instanceof MethodInsnNode m&&m.owner.equals(owner)&&m.name.equals(name)&&m.desc.equals(desc);}
 static boolean literal(AbstractInsnNode i,String value){return i instanceof LdcInsnNode n&&value.equals(n.cst);}
 static int local(AbstractInsnNode i,int opcode){if(i instanceof VarInsnNode v&&v.getOpcode()==opcode)return v.var;throw new IllegalStateException("Unexpected local");}
 static MethodNode require(ClassNode c,String name,String desc){return c.methods.stream().filter(m->m.name.equals(name)&&m.desc.equals(desc)).findFirst().orElseThrow(()->new IllegalStateException("Missing "+name+desc));}
 static List<AbstractInsnNode> real(MethodNode m){return Arrays.stream(m.instructions.toArray()).filter(i->i.getOpcode()>=0).toList();}
 static int only(List<AbstractInsnNode> i,Predicate<AbstractInsnNode> p){int a=after(i,-1,p);check(i.subList(a+1,i.size()).stream().noneMatch(p),"Anchor ambiguous");return a;}
 static int after(List<AbstractInsnNode> i,int a,Predicate<AbstractInsnNode> p){for(int n=a+1;n<i.size();n++)if(p.test(i.get(n)))return n;throw new IllegalStateException("Anchor absent after offset "+a);}
 static int before(List<AbstractInsnNode> i,int a,Predicate<AbstractInsnNode> p){for(int n=a-1;n>=0;n--)if(p.test(i.get(n))) return n;throw new IllegalStateException("Anchor absent before offset "+a);}
 static void check(boolean yes,String what){if(!yes)throw new IllegalStateException(what);}
}
