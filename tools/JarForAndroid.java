import java.io.*;
import java.util.*;
import java.util.jar.*;
/** Copy root Java-8 classes only from a verified multi-release jar into a fresh output. */
public final class JarForAndroid {
 public static void main(String[] a)throws Exception{
  File target=new File(a[1]);if(target.exists())throw new IOException("Output already exists");
  int count=0;try(JarFile in=new JarFile(a[0]);JarOutputStream out=new JarOutputStream(new FileOutputStream(target))){
   Enumeration<JarEntry> entries=in.entries();byte[] buf=new byte[16384];
   while(entries.hasMoreElements()){
    JarEntry e=entries.nextElement();String n=e.getName();
    if(e.isDirectory()||n.startsWith("META-INF/")||!n.endsWith(".class")||n.equals("module-info.class"))continue;
    JarEntry copy=new JarEntry(n);copy.setTime(0L);out.putNextEntry(copy);
    try(InputStream r=in.getInputStream(e)){int k;while((k=r.read(buf))!=-1)out.write(buf,0,k);}out.closeEntry();count++;
   }
  }System.out.println("Android dependency: "+count+" root classes");
 }
}
