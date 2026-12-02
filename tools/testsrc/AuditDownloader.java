import io.ghx.vpn.net.Downloader;
import java.io.*;import java.net.*;import java.util.*;import java.util.zip.GZIPOutputStream;
/** URLStreamHandler substitutes every request; never opens any socket. */
public final class AuditDownloader {
 static int checks;static final Queue<Response> responses=new ArrayDeque<>();static final List<Fake> opened=new ArrayList<>();
 static class Response {int status=200;String location,encoding;byte[] data=new byte[0];IOException problem;boolean zeroFirst;}
 static class Fake extends HttpURLConnection {
  final Response r;boolean disconnected,closed,errorRead;
  Fake(URL url,Response r){super(url);this.r=r;}
  public void connect(){}public boolean usingProxy(){return false;}public void disconnect(){disconnected=true;}
  public int getResponseCode()throws IOException{if(r.problem!=null)throw r.problem;return r.status;}
  public String getHeaderField(String k){return "Location".equals(k)?r.location:null;}
  public String getContentEncoding(){return r.encoding;}
  public InputStream getErrorStream(){errorRead=true;throw new AssertionError("Error body must not be read");}
  public InputStream getInputStream(){return new ByteArrayInputStream(r.data){boolean zero=r.zeroFirst;public synchronized int read(byte[] b,int o,int l){if(zero){zero=false;return 0;}return super.read(b,o,l);}public void close()throws IOException{closed=true;super.close();}};}
 }
 static void check(boolean b,String m){checks++;if(!b)throw new AssertionError(m);}
 static Response body(byte[] data){Response r=new Response();r.data=data;responses.add(r);return r;}
 static Response text(String s)throws Exception{return body(s.getBytes("UTF-8"));}
 static void clean(){responses.clear();opened.clear();}
 static void disconnected(){for(Fake f:opened)check(f.disconnected,"connection always disconnected");}
 static void reject(String url,String message)throws Exception {try{Downloader.fetch(url);throw new AssertionError("accepted "+message);}catch(IOException e){check(e.getCause()==null&&!e.getMessage().contains("private-token"),"sanitized error");if(message!=null)check(e.getMessage().contains(message),"expected safe reason "+message);}disconnected();}
 public static void main(String[] args)throws Exception {
  URL.setURLStreamHandlerFactory(new URLStreamHandlerFactory(){public URLStreamHandler createURLStreamHandler(String p){if(!p.equals("http")&&!p.equals("https"))return null;return new URLStreamHandler(){protected URLConnection openConnection(URL u)throws IOException{Response r=responses.poll();if(r==null)throw new AssertionError("Unexpected request");Fake f=new Fake(u,r);opened.add(f);return f;}};}});
  byte[] binary=new byte[]{0,1,(byte)255,10};body(binary);Downloader.Result result=Downloader.fetch("https://example.invalid/a");check(Arrays.equals(result.bytes,binary),"raw bytes preserved");check(opened.get(0).closed,"body closed");disconnected();clean();
  ByteArrayOutputStream gz=new ByteArrayOutputStream();try(GZIPOutputStream out=new GZIPOutputStream(gz)){out.write("gzip test".getBytes("UTF-8"));}body(gz.toByteArray()).encoding="GZip";check(Downloader.fetch("https://example.invalid/a").body.equals("gzip test"),"gzip decoded");check(opened.get(0).closed,"gzip closed");disconnected();clean();
  text("zero-read").zeroFirst=true;check(Downloader.fetch("https://example.invalid/a").body.equals("zero-read"),"zero-length read not EOF");disconnected();clean();
  body(new byte[8*1024*1024]);check(Downloader.fetch("https://example.invalid/a").bytes.length==8*1024*1024,"exact bound");disconnected();clean();
  body(new byte[8*1024*1024+1]);reject("https://example.invalid/a","8MB");check(opened.get(0).closed,"oversize closes");clean();
  Response redirect=text("");redirect.status=302;redirect.location="../b";text("done");check(Downloader.fetch("https://example.invalid/x/a").finalUrl.equals("https://example.invalid/b"),"relative redirect");disconnected();clean();
  redirect=text("");redirect.status=302;redirect.location="http://example.invalid/private-token";reject("https://example.invalid/a","降级");check(opened.size()==1,"downgrade never opened");clean();
  for(int i=0;i<6;i++){redirect=text("");redirect.status=302;redirect.location="/again";}reject("http://example.invalid/a",null);check(opened.size()==6,"bounded redirects");clean();
  redirect=text("");redirect.status=301;reject("http://example.invalid/a","Location");clean();
  Response err=text("private-token");err.status=401;reject("https://example.invalid/private-token","HTTP 401");check(!opened.get(0).errorRead,"error body not read");clean();
  text("private-token").encoding="gzip";reject("https://example.invalid/private-token",null);check(opened.get(0).closed,"malformed gzip closed");clean();
  for(IOException problem:new IOException[]{new IOException("private-token"),new UnknownHostException("private-token"),new SocketTimeoutException("private-token"),new javax.net.ssl.SSLException("private-token"),new ConnectException("private-token")}){text("").problem=problem;reject("https://example.invalid/private-token",null);clean();}
  reject("file:///private-token",null);reject("http://private-token@example.invalid/a",null);reject("https:///",null);check(opened.isEmpty(),"invalid URLs never opened");
  System.out.println("AuditDownloader: "+checks+" synthetic HTTP checks passed; no sockets/network");
 }
}
