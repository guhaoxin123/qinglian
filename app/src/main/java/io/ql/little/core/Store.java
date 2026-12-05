package io.ql.little.core;
import android.content.Context;
import android.util.AtomicFile;
import io.ql.little.sub.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
/** Single UI-process owner. One atomic snapshot; credentials never leave private files. */
public final class Store {
 public static final class Profile {public String id,name,url,raw;public long updated;public int revision;}
 public final List<Profile> profiles=new ArrayList<>();
 public String active="",selected="",dns="1.1.1.1";public boolean bypass=true,allowInsecure=false;public String language="auto";
 private final AtomicFile file;
 public Store(Context c)throws IOException{file=new AtomicFile(new File(c.getFilesDir(),"little-store.json"));load();}
 private void load()throws IOException{
  if(!file.getBaseFile().exists())return;
  try(InputStream in=file.openRead()){
   Map<String,Object> m=Json.parseObject(read(in,24*1024*1024));active=Data.text(m,"active","");selected=Data.text(m,"selected","");dns=Data.text(m,"dns","1.1.1.1");bypass=Json.bool(m,"bypass",true);allowInsecure=Boolean.TRUE.equals(m.get("allowInsecure"));language=Data.text(m,"language","auto");if(!Arrays.asList("auto","zh","en").contains(language))language="auto";
   Object p=m.get("profiles");if(!(p instanceof List))throw new IOException("配置文件格式错误，原文件未覆盖");
   for(Object x:(List<?>)p){if(!(x instanceof Map))throw new IOException("配置文件格式错误");Map<?,?> a=(Map<?,?>)x;Profile v=new Profile();v.id=Data.text(a,"id","");v.name=Data.text(a,"name","");v.url=Data.text(a,"url","");v.raw=Data.text(a,"raw","");v.updated=Long.parseLong(Data.text(a,"updated","0"));v.revision=Data.integer(a.get("revision"),1);profiles.add(v);}
  }catch(RuntimeException e){throw new IOException("无法读取本地配置；为保护原数据已停止写入",e);}
 }
 public synchronized void save()throws IOException{
  List<Object> list=new ArrayList<>();int total=0;for(Profile p:profiles){total+=p.raw.getBytes(StandardCharsets.UTF_8).length;list.add(Data.obj("id",p.id,"name",p.name,"url",p.url,"raw",p.raw,"updated",p.updated,"revision",p.revision));}
  if(total>20*1024*1024)throw new IOException("订阅总量超过 20 MiB");
  byte[] bytes=Data.json(Data.obj("active",active,"selected",selected,"dns",dns,"bypass",bypass,"allowInsecure",allowInsecure,"language",language,"profiles",list)).getBytes(StandardCharsets.UTF_8);
  if(bytes.length>24*1024*1024)throw new IOException("序列化后的订阅总量超过 24 MiB");
   FileOutputStream out=null;try{out=file.startWrite();out.write(bytes);file.finishWrite(out);}catch(IOException e){if(out!=null)file.failWrite(out);throw e;}
 }
 public Profile current(){for(Profile p:profiles)if(p.id.equals(active))return p;return null;}
 public Node node(){Profile p=current();if(p==null)return null;for(Node n:Importer.parse(p.raw).nodes)if(LeafConfig.key(n).equals(selected))return n;return null;}
 public static String read(InputStream in,int limit)throws IOException{
  ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(out.size()+n>limit)throw new IOException("内容超过大小上限");out.write(b,0,n);}return new String(out.toByteArray(),StandardCharsets.UTF_8);
 }
}
