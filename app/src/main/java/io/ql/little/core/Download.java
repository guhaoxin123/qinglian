package io.ql.little.core;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPInputStream;
/** Bounded cancellable download; no cookies, logs, global proxy or relaxed TLS verifier. */
public final class Download {
 private Download(){}
 public static URI validate(String s){try{URI u=new URI(s.trim());if(!("https".equalsIgnoreCase(u.getScheme())||"http".equalsIgnoreCase(u.getScheme()))||u.getHost()==null||u.getUserInfo()!=null||u.getFragment()!=null)throw new Exception();return u;}catch(Exception e){throw new IllegalArgumentException("请输入完整 HTTP(S) 订阅地址；不支持 userinfo 或 fragment");}}
 public static String get(String url)throws IOException{return new Request().get(url,60000L);}
 public interface ConnectionFactory {HttpURLConnection open(URL url)throws IOException;}
 public static final class Request {
  private final ConnectionFactory factory;
  public Request(){this(url->(HttpURLConnection)url.openConnection(Proxy.NO_PROXY));}
  public Request(ConnectionFactory factory){this.factory=factory;}
  private volatile boolean cancelled;private volatile HttpURLConnection connection;
  public void cancel(){cancelled=true;HttpURLConnection c=connection;if(c!=null)c.disconnect();}
  private int remaining(long end,int maximum)throws IOException{
   long ms=(end-System.nanoTime())/1000000L;if(cancelled||Thread.currentThread().isInterrupted()||ms<=0)throw new InterruptedIOException("Subscription request stopped");return (int)Math.min(maximum,Math.max(1,ms));
  }
  public String get(String url,long timeoutMs)throws IOException{
   long end=System.nanoTime()+Math.min(60000L,Math.max(1,timeoutMs))*1000000L;
   URI uri=validate(url);for(int redirect=0;redirect<6;redirect++){
    remaining(end,15000);HttpURLConnection c=factory.open(uri.toURL());connection=c;
    try{
     c.setConnectTimeout(remaining(end,15000));c.setReadTimeout(remaining(end,20000));c.setInstanceFollowRedirects(false);c.setRequestProperty("User-Agent","QinglianLittle/1.3");c.setRequestProperty("Accept-Encoding","gzip");
     int code=c.getResponseCode();remaining(end,20000);
     if(code==301||code==302||code==303||code==307||code==308){String location=c.getHeaderField("Location");if(location==null)throw new IOException("重定向缺少地址");URI next=validate(uri.resolve(location).toString());if(uri.getScheme().equalsIgnoreCase("https")&&!next.getScheme().equalsIgnoreCase("https"))throw new IOException("拒绝 HTTPS 降级为 HTTP");uri=next;continue;}
     if(code!=200)throw new IOException("订阅服务器返回 HTTP "+code);if(c.getContentLengthLong()>Importer.MAX_BYTES)throw new IOException("订阅超过 2 MiB 上限");
     c.setReadTimeout(remaining(end,20000));String enc=c.getHeaderField("Content-Encoding");
     try(InputStream in="gzip".equalsIgnoreCase(enc)?new GZIPInputStream(c.getInputStream()):c.getInputStream()){
      ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[8192];for(;;){c.setReadTimeout(remaining(end,20000));int n=in.read(b);remaining(end,20000);if(n<0)break;if(out.size()+n>Importer.MAX_BYTES)throw new IOException("内容超过大小上限");out.write(b,0,n);}return new String(out.toByteArray(),StandardCharsets.UTF_8);
     }
    }finally{connection=null;c.disconnect();}
   }throw new IOException("重定向次数过多");
  }
 }
}
