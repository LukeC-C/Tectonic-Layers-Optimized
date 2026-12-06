import java.io.*; import java.net.*; import java.nio.file.*; import java.util.*;
import org.objectweb.asm.*; import org.objectweb.asm.util.*;
public class Verify { public static void main(String[] a) throws Exception {
  List<URL> urls=new ArrayList<>(); for (String p: a[1].split(";")) if(!p.isBlank()) urls.add(Path.of(p).toUri().toURL());
  ClassLoader cl=new URLClassLoader(urls.toArray(new URL[0]), null);
  for (int i=2;i<a.length;i++){ StringWriter sw=new StringWriter();
    CheckClassAdapter.verify(new ClassReader(Files.readAllBytes(Path.of(a[0], a[i]+".class"))), cl, false, new PrintWriter(sw));
    String r=sw.toString(); System.out.println(a[i]+": "+(r.isEmpty()?"OK":r.substring(0,Math.min(3000,r.length())))); } } }
