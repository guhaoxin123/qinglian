import io.ql.little.core.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.GZIPOutputStream;

/** Synthetic model, fake transport and localhost HTTP tests; no private data, jobs or VPN. */
public final class SubscriptionUpdateTest {
 static int checks;static final String A="socks5://127.0.0.1:1080#A",B="socks5://127.0.0.1:1081#B";
 static final long NOW=1760000000000L;
 interface Work{void run()throws Exception;}
 static void ok(boolean b,String m){checks++;if(!b)throw new AssertionError(m);}
 static void eq(Object a,Object b,String m){ok(Objects.equals(a,b),m);}
 static void rejects(Work w,String m)throws Exception{boolean caught=false;try{w.run();}catch(IOException|IllegalArgumentException e){caught=true;}ok(caught,m);}
 static String key(String raw){return LeafConfig.key(Importer.parse(raw).nodes.get(0));}
 static StoreData model()throws Exception{StoreData s=new StoreData();StoreData.Profile p=new StoreData.Profile();p.id="one";p.name="Fixture";p.url="https://example.org/sub?token=synthetic";p.raw=A;p.revision=3;p.updated=NOW-2*86400000L;s.profiles.add(p);s.active=p.id;s.selected=key(A);s.autoUpdate=true;return s;}
 static StoreData roundtrip(StoreData s)throws Exception{StoreData out=new StoreData();out.decode(new String(s.encode(),StandardCharsets.UTF_8));return out;}
 public static void main(String[] args)throws Exception{migration();policy();downloads();loopback();System.out.println("PASS "+checks+" subscription assertions; synthetic model/transport + localhost HTTP only; no APK/jobs/VPN/private data");}
 static void migration()throws Exception{
  StoreData s=new StoreData();s.decode("{\"active\":\"old\",\"selected\":\"keep\",\"dns\":\"8.8.8.8\",\"bypass\":false,\"allowInsecure\":true,\"language\":\"en\",\"profiles\":[{\"id\":\"old\",\"name\":\"Old\",\"url\":\"https://example.org/sub\",\"raw\":\"socks5://127.0.0.1:1080\",\"updated\":12345,\"revision\":2}]}");
  ok(!s.autoUpdate&&s.autoUnmetered&&s.autoHours==24,"1.2 migration secure auto defaults");eq(s.active,"old","active migration");eq(s.selected,"keep","selection migration");eq(s.dns,"8.8.8.8","DNS migration");ok(!s.bypass&&s.allowInsecure,"existing explicit TLS and LAN preferences preserved");eq(s.language,"en","English preserved");eq(s.current().updated,12345L,"timestamp preserved");eq(s.current().revision,2,"revision preserved");eq(s.current().autoResult,"","old profile status defaults");
  s.autoUpdate=true;s.autoHours=6;s.autoUnmetered=false;s.autoRevision=7;s.current().autoChecked=12399;s.current().autoResult="failed";StoreData copy=roundtrip(s);
  ok(copy.autoUpdate&&!copy.autoUnmetered&&copy.autoHours==6&&copy.autoRevision==7,"auto settings persisted");eq(copy.current().raw,s.current().raw,"private raw persisted exactly");eq(copy.current().autoResult,"failed","status persisted");eq(copy.current().autoChecked,12399L,"check time persisted");eq(copy.node(),null,"nonexistent selection never auto selected");
  StoreData d=new StoreData();d.decode("{\"autoUpdate\":\"true\",\"autoUnmetered\":\"false\",\"autoHours\":1,\"language\":\"xx\",\"profiles\":[]}");ok(!d.autoUpdate&&d.autoUnmetered&&d.autoHours==24,"invalid settings do not silently opt in");eq(d.language,"auto","language sanitized");
  rejects(()->new StoreData().decode("{}"),"missing profiles rejected");rejects(()->new StoreData().decode("{\"profiles\":[{\"id\":\"x\"},{\"id\":\"x\"}]}"),"duplicate IDs rejected");rejects(()->new StoreData().decode("{\"profiles\":[{\"id\":\"\"}]}"),"empty ID rejected");
  StoreData many=new StoreData();for(int i=0;i<21;i++){StoreData.Profile p=new StoreData.Profile();p.id="p"+i;many.profiles.add(p);}rejects(many::encode,"profile count bound");
 }
 static void policy()throws Exception{
  StoreData s=model();StoreData.Profile p=s.current();ok(SubscriptionUpdate.due(s,p,NOW),"old URL due");s.autoUpdate=false;ok(!SubscriptionUpdate.due(s,p,NOW),"off means no fetch");s.autoUpdate=true;String url=p.url;p.url="";ok(!SubscriptionUpdate.due(s,p,NOW),"local import never fetched");p.url=url;
  for(int h:new int[]{6,12,24}){s.autoHours=h;p.updated=NOW-h*3600000L+1;ok(!SubscriptionUpdate.due(s,p,NOW),"interval not reached");p.updated--;ok(SubscriptionUpdate.due(s,p,NOW),"interval boundary");}
  p.autoChecked=NOW;ok(!SubscriptionUpdate.due(s,p,NOW),"failed recent check throttled");p.updated=NOW+99999;p.autoChecked=0;ok(SubscriptionUpdate.due(s,p,NOW),"clock rollback gets one check");p.autoChecked=NOW;ok(!SubscriptionUpdate.due(s,p,NOW+1),"clock rollback cannot loop against future success timestamp");
  s=model();p=s.current();SubscriptionUpdate.Task task=new SubscriptionUpdate.Task(s,p);String raw=p.raw;int rev=p.revision;
  ok(SubscriptionUpdate.apply(s,task,SubscriptionUpdate.failed(),NOW),"failure records status");eq(p.raw,raw,"failure keeps nodes");eq(p.revision,rev,"failure keeps revision");eq(p.updated,NOW-2*86400000L,"failure keeps update timestamp");eq(s.selected,key(A),"failure keeps selection");eq(p.autoResult,"failed","failure status");
  task=new SubscriptionUpdate.Task(s,p);ok(SubscriptionUpdate.apply(s,task,SubscriptionUpdate.prepare(A,false),NOW),"unchanged response accepted");eq(p.autoResult,"unchanged","no-change status");eq(p.revision,rev,"unchanged revision stable");eq(p.updated,NOW,"successful check time recorded");
  task=new SubscriptionUpdate.Task(s,p);ok(SubscriptionUpdate.apply(s,task,SubscriptionUpdate.prepare(A+"\n"+B,false),NOW+1),"changed response accepted");eq(p.revision,rev+1,"changed revision incremented");eq(s.selected,key(A),"existing selection retained");eq(p.autoResult,"updated","changed status");
  task=new SubscriptionUpdate.Task(s,p);ok(SubscriptionUpdate.apply(s,task,SubscriptionUpdate.prepare(B,false),NOW+2),"removed selected node accepted");eq(s.selected,"","removed selection cleared without choosing/connecting another node");eq(p.name,"Fixture","profile name preserved");eq(p.url,url,"URL remains original, not replaced by redirect");
  s=model();p=s.current();task=new SubscriptionUpdate.Task(s,p);s.active="other";String oldSelected=s.selected;SubscriptionUpdate.apply(s,task,SubscriptionUpdate.prepare(B,false),NOW);eq(s.selected,oldSelected,"inactive subscription never changes current selection");
  for(int action=0;action<7;action++){s=model();p=s.current();task=new SubscriptionUpdate.Task(s,p);if(action==0)s.autoUpdate=false;if(action==1)s.autoRevision++;if(action==2)s.autoHours=6;if(action==3)s.autoUnmetered=false;if(action==4)s.allowInsecure=true;if(action==5)p.revision++;if(action==6)p.url="https://example.net/changed";String before=new String(s.encode(),StandardCharsets.UTF_8);ok(!SubscriptionUpdate.apply(s,task,SubscriptionUpdate.prepare(B,false),NOW),"stale setting/profile result rejected");eq(new String(s.encode(),StandardCharsets.UTF_8),before,"stale result leaves all fields unchanged");}
  s=model();task=new SubscriptionUpdate.Task(s,s.current());s.profiles.clear();ok(!SubscriptionUpdate.apply(s,task,SubscriptionUpdate.failed(),NOW),"deleted subscription never resurrected");
  for(String value:new String[]{"trojan://test@example.org:443?allowInsecure=1",A+"\nvless://invalid", "vless://12345678-1234-1234-1234-123456789abc@example.org:443?security=reality&pbk=test"}){s=model();p=s.current();task=new SubscriptionUpdate.Task(s,p);SubscriptionUpdate.Result result=SubscriptionUpdate.prepare(value,false);eq(result.status,"review","partial/all-unusable list needs review");SubscriptionUpdate.apply(s,task,result,NOW);eq(p.raw,A,"review preserves old list");eq(s.selected,key(A),"review preserves selected node");}
  rejects(()->SubscriptionUpdate.prepare("",false),"empty response rejected");rejects(()->SubscriptionUpdate.prepare("<html>error</html>",false),"error page rejected");
  I18n.setLanguage("en");eq(I18n.t("更新"),"Update","manual English wording");for(String k:new String[]{"订阅自动更新","自动更新：关闭（点击开启）","每 6 小时","每 12 小时","每 24 小时","自动更新网络：仅不计费网络",SubscriptionUpdate.status("failed"),SubscriptionUpdate.status("review"),SubscriptionUpdate.status("unchanged")})ok(!I18n.t(k).equals(k),"English updater mapping");I18n.setLanguage("zh");eq(I18n.t("更新"),"更新","Chinese wording");
 }
 static class Fake extends HttpURLConnection {
  byte[] bytes=A.getBytes(StandardCharsets.UTF_8);int code=200;String location,encoding;long declared=-1;boolean disconnected;long delay;
  Fake(URL u){super(u);}public void disconnect(){disconnected=true;}public boolean usingProxy(){return false;}public void connect(){}
  public int getResponseCode()throws IOException{if(delay>0)try{Thread.sleep(delay);}catch(InterruptedException e){throw new InterruptedIOException();}return code;}
  public String getHeaderField(String name){return name.equals("Location")?location:name.equals("Content-Encoding")?encoding:null;}
  public long getContentLengthLong(){return declared;}
  public InputStream getInputStream(){return new ByteArrayInputStream(bytes);}
 }
 static void downloads()throws Exception{
  List<Fake> seen=new ArrayList<>();Download.Request r=new Download.Request(u->{Fake f=new Fake(u);seen.add(f);return f;});eq(r.get("https://example.org/sub",1000),A,"fake strict HTTPS transport");Fake f=seen.get(0);ok(f.disconnected,"connection always closed");ok(!f.getInstanceFollowRedirects(),"redirects explicitly validated");eq(f.getRequestProperty("User-Agent"),"QinglianLittle/1.3","current user agent");ok(f.getConnectTimeout()>0&&f.getReadTimeout()>0,"timeouts bounded");
  final byte[] gz;try(ByteArrayOutputStream out=new ByteArrayOutputStream()){try(GZIPOutputStream zip=new GZIPOutputStream(out)){zip.write(A.getBytes(StandardCharsets.UTF_8));}gz=out.toByteArray();}
  eq(new Download.Request(u->{Fake x=new Fake(u);x.encoding="gzip";x.bytes=gz;return x;}).get("http://example.org/sub",1000),A,"gzip decoded");
  seen.clear();eq(new Download.Request(u->{Fake x=new Fake(u);seen.add(x);if(seen.size()==1){x.code=302;x.location="/next";}return x;}).get("https://example.org/sub",1000),A,"relative redirect accepted");eq(seen.get(1).getURL().toString(),"https://example.org/next","redirect resolved exactly");ok(seen.get(0).disconnected,"redirect source closed");
  rejects(()->new Download.Request(u->{Fake x=new Fake(u);x.code=302;x.location="http://example.org/sub";return x;}).get("https://example.org/sub",1000),"HTTPS downgrade refused");
  rejects(()->new Download.Request(u->{Fake x=new Fake(u);x.code=302;x.location="https://example.org/sub";return x;}).get("https://example.org/sub",1000),"redirect loop bounded");
  rejects(()->new Download.Request(u->{Fake x=new Fake(u);x.code=302;return x;}).get("https://example.org/sub",1000),"redirect without Location refused");
  rejects(()->new Download.Request(u->{Fake x=new Fake(u);x.code=403;return x;}).get("https://example.org/sub",1000),"server error refused");
  rejects(()->new Download.Request(u->{Fake x=new Fake(u);x.declared=Importer.MAX_BYTES+1;return x;}).get("https://example.org/sub",1000),"declared size limit");
  rejects(()->new Download.Request(u->{Fake x=new Fake(u);x.bytes=new byte[Importer.MAX_BYTES+1];return x;}).get("https://example.org/sub",1000),"stream size limit");
  rejects(()->new Download.Request(u->{Fake x=new Fake(u);x.delay=40;return x;}).get("https://example.org/sub",5),"total deadline checked");
  Download.Request cancelled=new Download.Request(u->{throw new AssertionError("cancelled request must not open");});cancelled.cancel();rejects(()->cancelled.get("https://example.org/sub",1000),"pre-cancel prevents request");
  rejects(()->Download.validate("https://user:pass@example.org/sub"),"userinfo forbidden");rejects(()->Download.validate("https://example.org/sub#fragment"),"fragment forbidden");rejects(()->Download.validate("file:///tmp/sub"),"non-HTTP forbidden");
 }
 static void loopback()throws Exception{
  AtomicReference<Throwable> error=new AtomicReference<>();try(ServerSocket server=new ServerSocket(0,1,InetAddress.getByName("127.0.0.1"))){server.setSoTimeout(5000);Thread t=new Thread(()->{try(Socket socket=server.accept()){socket.setSoTimeout(5000);BufferedReader in=new BufferedReader(new InputStreamReader(socket.getInputStream(),StandardCharsets.US_ASCII));String line;while((line=in.readLine())!=null&&!line.isEmpty()){}byte[] b=A.getBytes(StandardCharsets.UTF_8);OutputStream out=socket.getOutputStream();out.write(("HTTP/1.1 200 OK\r\nContent-Length: "+b.length+"\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));out.write(b);out.flush();}catch(Throwable e){error.set(e);}});t.setDaemon(true);t.start();eq(Download.get("http://127.0.0.1:"+server.getLocalPort()+"/synthetic"),A,"production HttpURLConnection loopback download");t.join(6000);ok(!t.isAlive()&&error.get()==null,"loopback server completes without external traffic");}
 }
}
