package io.ql.little.core;
import io.ql.little.sub.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Plain snapshot model shared by production storage and synthetic JVM/ART tests. */
public class StoreData {
 public static final class Profile {
  public String id="",name="",url="",raw="",autoResult="";
  public long updated,autoChecked;public int revision;
 }
 public final List<Profile> profiles=new ArrayList<>();
 public final SortedSet<String> excludedApps=new TreeSet<>();
 public String active="",selected="",dns="1.1.1.1",language="auto";
 public boolean bypass=true,allowInsecure=false,autoUpdate=false,autoUnmetered=true;
 public int autoHours=24;public long autoRevision;
 public void decode(String text)throws IOException{
  try{
   Map<String,Object> m=Json.parseObject(text);active=Data.text(m,"active","");selected=Data.text(m,"selected","");dns=Data.text(m,"dns","1.1.1.1");bypass=Json.bool(m,"bypass",true);allowInsecure=Boolean.TRUE.equals(m.get("allowInsecure"));language=Data.text(m,"language","auto");if(!Arrays.asList("auto","zh","en").contains(language))language="auto";
   autoUpdate=Boolean.TRUE.equals(m.get("autoUpdate"));autoUnmetered=!Boolean.FALSE.equals(m.get("autoUnmetered"));autoHours=Data.integer(m.get("autoHours"),24);if(autoHours!=6&&autoHours!=12&&autoHours!=24)autoHours=24;autoRevision=nonnegative(m,"autoRevision");
   excludedApps.clear();excludedApps.addAll(AppExclusions.parse(m.get("excludedApps")));
   Object p=m.get("profiles");if(!(p instanceof List)||((List<?>)p).size()>20)throw new IOException("配置文件格式错误，原文件未覆盖");
   profiles.clear();Set<String> ids=new HashSet<>();for(Object x:(List<?>)p){if(!(x instanceof Map))throw new IOException("配置文件格式错误");Map<?,?> a=(Map<?,?>)x;Profile v=new Profile();v.id=Data.text(a,"id","");v.name=Data.text(a,"name","");v.url=Data.text(a,"url","");v.raw=Data.text(a,"raw","");v.updated=nonnegative(a,"updated");v.revision=Data.integer(a.get("revision"),1);v.autoChecked=nonnegative(a,"autoChecked");v.autoResult=Data.text(a,"autoResult","");if(!Arrays.asList("","updated","unchanged","failed","review").contains(v.autoResult))v.autoResult="";if(v.id.isEmpty()||!ids.add(v.id)||v.revision<0)throw new IOException("配置文件格式错误");profiles.add(v);}
  }catch(RuntimeException e){throw new IOException("无法读取本地配置；为保护原数据已停止写入",e);}
 }
 private static long nonnegative(Map<?,?> m,String key){try{return Math.max(0,Long.parseLong(Data.text(m,key,"0")));}catch(NumberFormatException e){return 0;}}
 public byte[] encode()throws IOException{
  final List<String> exclusionList;try{exclusionList=new ArrayList<>(AppExclusions.parse(excludedApps));}catch(IllegalArgumentException e){throw new IOException("应用排除列表无效",e);}
   List<Object> list=new ArrayList<>();long total=0;for(Profile p:profiles){total+=p.raw.getBytes(StandardCharsets.UTF_8).length;list.add(Data.obj("id",p.id,"name",p.name,"url",p.url,"raw",p.raw,"updated",p.updated,"revision",p.revision,"autoChecked",p.autoChecked,"autoResult",p.autoResult));}
  if(profiles.size()>20||total>20*1024*1024)throw new IOException("订阅总量超过 20 MiB");
  byte[] bytes=Data.json(Data.obj("active",active,"selected",selected,"dns",dns,"bypass",bypass,"allowInsecure",allowInsecure,"language",language,"autoUpdate",autoUpdate,"autoHours",autoHours,"autoUnmetered",autoUnmetered,"autoRevision",autoRevision,"excludedApps",exclusionList,"profiles",list)).getBytes(StandardCharsets.UTF_8);
  if(bytes.length>24*1024*1024)throw new IOException("序列化后的订阅总量超过 24 MiB");return bytes;
 }
 public Profile current(){return find(active);}
 public Profile find(String id){for(Profile p:profiles)if(p.id.equals(id))return p;return null;}
 public Node node(){Profile p=current();if(p==null)return null;for(Node n:Importer.parse(p.raw).nodes)if(LeafConfig.key(n).equals(selected))return n;return null;}
}
