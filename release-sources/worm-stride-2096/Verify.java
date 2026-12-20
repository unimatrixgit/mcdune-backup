class Verify {
 public static void main(String[] args)throws Exception{
  for(String n:args) Class.forName("com.example.dunerealms."+n,false,Verify.class.getClassLoader()).getDeclaredMethods();
 }
}
