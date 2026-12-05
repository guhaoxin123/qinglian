import io.ql.little.core.*;
import java.io.*;import java.net.*;import java.nio.charset.StandardCharsets;import java.nio.file.*;import java.util.*;
/** Completely synthetic network: injected HttpURLConnection never opens a socket. */
public final class Update15Test {
 static Path tempRoot;static int checks;interface Test{void run()throws Exception;}static void ok(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}static void reject(Test r)throws Exception{boolean fail=false;try{r.run();}catch(Exception e){fail=true;}ok(fail,"must reject");}
 static final byte[] APK="synthetic-apk".getBytes(StandardCharsets.UTF_8);static final String DIGEST="sha256:"+Data.hex(Data.digest(APK));
 static String url(String v){return UpdatePolicy.REPO+"/releases/download/little-v"+v+"/qinglian-little_"+v+"-arm64.apk";}
 static Map<String,Object> asset(String v){return Data.obj("name","qinglian-little_"+v+"-arm64.apk","state","uploaded","size",(long)APK.length,"digest",DIGEST,"browser_download_url",url(v));}
 static Map<String,Object> release(String v){return Data.obj("tag_name","little-v"+v,"draft",false,"prerelease",true,"body","synthetic release","assets",Arrays.asList(asset(v)));}
 static String page(Object... releases){return Data.json(Arrays.asList(releases));}
 static UpdatePolicy.Release target(){return new UpdatePolicy.Release("little-v1.6","qinglian-little_1.6-arm64.apk",url("1.6"),DIGEST,APK.length,"");}
 static class Fake extends HttpURLConnection {
  byte[] bytes;int code=200;long length=-1;boolean ended,closed;Map<String,String> headers=new HashMap<>();Runnable reading;
  Fake(URL u,byte[] b){super(u);bytes=b;}Fake(URL u,String s){this(u,s.getBytes(StandardCharsets.UTF_8));}
  public void connect(){} public boolean usingProxy(){return false;}public void disconnect(){ended=true;}
  public int getResponseCode(){return code;}public long getContentLengthLong(){return length;}public String getHeaderField(String k){return headers.get(k);}
  public InputStream getInputStream(){return new ByteArrayInputStream(bytes){public synchronized int read(byte[] b,int o,int l){if(reading!=null)reading.run();return super.read(b,o,l);}public void close(){closed=true;}};}
 }
 static class Mock implements UpdateRequest.Factory {List<Fake> made=new ArrayList<>();int count;java.util.function.Function<URL,Fake> responder;Mock(java.util.function.Function<URL,Fake> f){responder=f;}public HttpURLConnection open(URL u){count++;Fake f=responder.apply(u);made.add(f);return f;}}
 static void policy()throws Exception {
  ok(UpdatePolicy.MAX_APK==15000000L,"decimal size cap");ok(UpdatePolicy.compare("1.10","1.9")>0,"numeric order");ok(UpdatePolicy.compare("1.5","1.5.0")==0,"trailing zeros");ok(UpdatePolicy.compare("2.0","1.999999")>0,"major");
  for(String v:new String[]{"v1.5","little-v1.5","1","1.05","1.5-beta","1.5.0.0.1","1.1000000","-1.5","1.5 ","1.5/",""})reject(()->UpdatePolicy.normalize(v));
  ok(UpdatePolicy.due(true,0,10),"first");ok(!UpdatePolicy.due(false,0,10),"off");ok(!UpdatePolicy.due(true,1,UpdatePolicy.INTERVAL),"daily bound");ok(UpdatePolicy.due(true,1,UpdatePolicy.INTERVAL+1),"daily");ok(UpdatePolicy.due(true,100,99),"clock rollback");
  for(int p=1;p<=10;p++)ok(UpdatePolicy.apiUrl(UpdatePolicy.page(p)),"page");reject(()->UpdatePolicy.page(11));ok(!UpdatePolicy.apiUrl(UpdatePolicy.API+"/latest"),"no latest");
  for(String u:new String[]{"http://github.com/x","https://github.com.evil.invalid/x","https://evil.invalid/x","https://github.com@evil.invalid/x","https://u@github.com/x","https://github.com:444/x","https://github.com/x#frag","file:///tmp/apk"})ok(!UpdatePolicy.downloadHost(u),"reject bad origin");
  for(String u:new String[]{url("1.6"),"https://release-assets.githubusercontent.com/path?token=synthetic","https://objects.githubusercontent.com/path"})ok(UpdatePolicy.downloadHost(u),"allowed HTTPS origin");
  ok(UpdatePolicy.parsePage(page(release("1.6"),Data.obj("tag_name","v999.0","draft",false))).newest.version.equals("1.6"),"ignore standard channel");
  ok(UpdatePolicy.parsePage(page(release("1.9"),release("1.10"),release("1.8"))).newest.version.equals("1.10"),"not listing order");
  Map<String,Object> draft=release("9.0");draft.put("draft",true);ok(UpdatePolicy.parsePage(page(draft)).newest==null,"no draft");ok(UpdatePolicy.parsePage("[]").count==0,"empty");
  for(String s:new String[]{"{}","null","[1]",page(Data.obj("tag_name","little-v1.6","draft",false,"prerelease",true,"assets",Collections.emptyList())),"["+String.join(",",Collections.nCopies(21,"{}"))+"]"})reject(()->UpdatePolicy.parsePage(s));
  for(String field:new String[]{"name","state","size","digest","browser_download_url"}){Map<String,Object> a=asset("1.6"),r=release("1.6");a.remove(field);r.put("assets",Arrays.asList(a));reject(()->UpdatePolicy.parsePage(page(r)));}
  for(Object size:new Object[]{0L,-1L,15000001L,"12",12.1}){Map<String,Object> a=asset("1.6"),r=release("1.6");a.put("size",size);r.put("assets",Arrays.asList(a));reject(()->UpdatePolicy.parsePage(page(r)));}
  Map<String,Object> dup=release("1.6");dup.put("assets",Arrays.asList(asset("1.6"),asset("1.6")));reject(()->UpdatePolicy.parsePage(page(dup)));
  for(String tag:new String[]{"v1.6","little-v01.6","little-v1.6-beta"})reject(()->new UpdatePolicy.Release(tag,"qinglian-little_1.6-arm64.apk",url("1.6"),DIGEST,12,""));
  for(String u:new String[]{url("1.6")+"?x=1",url("1.6")+"#x",url("1.5"),"https://evil.invalid/x.apk"})reject(()->new UpdatePolicy.Release("little-v1.6","qinglian-little_1.6-arm64.apk",u,DIGEST,12,""));
  I18n.setLanguage("en");for(String k:new String[]{"应用更新","自动检查 Little 新版","更新设置保存失败","检查 / 下载应用更新","发现 Little 新版：","稍后","查看更新","轻连 Little 1.5"})ok(!I18n.t(k).equals(k),"English mapping");I18n.setLanguage("zh");
 }
 static void network()throws Exception{
  Mock m=new Mock(u->new Fake(u,page(release("1.6"))));UpdatePolicy.Release r=new UpdateRequest(m).latest();ok(r.version.equals("1.6")&&m.count==1,"one-page check");Fake f=m.made.get(0);ok(f.ended&&f.closed&&!f.getInstanceFollowRedirects()&&!f.getUseCaches(),"cleanup/no auto redirects/cache");ok("identity".equals(f.getRequestProperty("Accept-Encoding"))&&f.getConnectTimeout()>0&&f.getReadTimeout()>0,"bounded HTTPS config");
  String full="["+String.join(",",Collections.nCopies(20,Data.json(Data.obj("tag_name","v9.0","draft",false))))+"]";Mock pages=new Mock(u->new Fake(u,u.getQuery().endsWith("page=1")?full:page(release("1.7"))));ok(new UpdateRequest(pages).latest().version.equals("1.7")&&pages.count==2,"pagination past full channel");
  Mock many=new Mock(u->new Fake(u,full));reject(()->new UpdateRequest(many).latest());ok(many.count==10,"finite scan");
  for(int code:new int[]{302,403,429,500}){Mock bad=new Mock(u->{Fake x=new Fake(u,"");x.code=code;x.headers.put("Location",UpdatePolicy.page(1));return x;});reject(()->new UpdateRequest(bad).latest());ok(bad.count==1&&bad.made.get(0).ended,"API never redirects, closes errors");}
  Mock enc=new Mock(u->{Fake x=new Fake(u,"[]");x.headers.put("Content-Encoding","gzip");return x;});reject(()->new UpdateRequest(enc).latest());
  Mock big=new Mock(u->new Fake(u,new byte[UpdatePolicy.MAX_JSON+1]));reject(()->new UpdateRequest(big).latest());Mock declared=new Mock(u->{Fake x=new Fake(u,"[]");x.length=UpdatePolicy.MAX_JSON+1;return x;});reject(()->new UpdateRequest(declared).latest());
  Mock none=new Mock(u->new Fake(u,"[]"));reject(()->new UpdateRequest(none).latest());UpdateRequest cancelled=new UpdateRequest(none);int before=none.count;cancelled.close();reject(cancelled::latest);ok(before==none.count,"pre-cancel prevents network");
  Path temp=Files.createTempFile(tempRoot,"little-update-synthetic-",".apk").toRealPath();try{
   Mock good=new Mock(u->new Fake(u,APK));final long[] progress={0};new UpdateRequest(good).download(target(),temp.toFile(),(done,total)->progress[0]=done);ok(Arrays.equals(Files.readAllBytes(temp),APK)&&progress[0]==APK.length,"stream/hash/progress");
   for(byte[] data:new byte[][]{new byte[APK.length],new byte[APK.length-1],new byte[APK.length+1]}){Mock wrong=new Mock(u->new Fake(u,data));reject(()->new UpdateRequest(wrong).download(target(),temp.toFile(),null));ok(wrong.made.get(0).ended&&wrong.made.get(0).closed,"bad bytes close");}
   Mock wrongLength=new Mock(u->{Fake x=new Fake(u,APK);x.length=APK.length+1;return x;});reject(()->new UpdateRequest(wrongLength).download(target(),temp.toFile(),null));
   Mock redirect=new Mock(u->{Fake x=new Fake(u,APK);if(u.getHost().equals("github.com")){x.code=302;x.headers.put("Location","https://release-assets.githubusercontent.com/synthetic");}return x;});new UpdateRequest(redirect).download(target(),temp.toFile(),null);ok(redirect.count==2,"whitelisted CDN");
   for(String location:new String[]{"http://github.com/x","https://evil.invalid/a.apk","https://github.com:444/x","https://u@github.com/x"}){Mock evil=new Mock(u->{Fake x=new Fake(u,APK);x.code=302;x.headers.put("Location",location);return x;});reject(()->new UpdateRequest(evil).download(target(),temp.toFile(),null));ok(evil.count==1,"never opens forbidden redirect");}
   Mock loop=new Mock(u->{Fake x=new Fake(u,APK);x.code=302;x.headers.put("Location",url("1.6"));return x;});reject(()->new UpdateRequest(loop).download(target(),temp.toFile(),null));ok(loop.count==6,"redirect cap");
   final UpdateRequest[] timed={null};Mock timeout=new Mock(u->{Fake x=new Fake(u,APK);x.reading=()->{try{java.lang.reflect.Field d=UpdateRequest.class.getDeclaredField("deadline");d.setAccessible(true);d.setLong(timed[0],System.nanoTime()-1);}catch(Exception e){throw new AssertionError(e);}};return x;});timed[0]=new UpdateRequest(timeout);reject(()->timed[0].download(target(),temp.toFile(),null));ok(timeout.made.get(0).ended&&timeout.made.get(0).closed,"expired request deadline closes stream");
   final UpdateRequest[] ref={null};Mock cancel=new Mock(u->{Fake x=new Fake(u,APK);x.reading=()->ref[0].cancel();return x;});ref[0]=new UpdateRequest(cancel);reject(()->ref[0].download(target(),temp.toFile(),null));ok(cancel.made.get(0).closed,"midread cancellation");
  }finally{Files.delete(temp);}
 }
 public static void main(String[] args)throws Exception{tempRoot=Paths.get(args[0]).toRealPath();policy();network();System.out.println("Update15Test: "+checks+" checks passed; injected synthetic HTTPS, no real network/install/VPN");}
}
