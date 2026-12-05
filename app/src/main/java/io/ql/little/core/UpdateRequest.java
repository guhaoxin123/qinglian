package io.ql.little.core;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
/** No cookies, credentials, relaxed TLS, external URLs or system-proxy fallback. */
public class UpdateRequest implements AutoCloseable {
 public interface Factory {HttpURLConnection open(URL url)throws IOException;}
 public interface Progress {void bytes(long done,long total);}
 private final Factory factory;private volatile boolean cancelled;private volatile HttpURLConnection connection;private volatile InputStream input;private Timer timer;private long deadline;
 public UpdateRequest(){this(url->(HttpURLConnection)url.openConnection(Proxy.NO_PROXY));}
 public UpdateRequest(Factory f){factory=f;}
 protected void active()throws IOException{if(cancelled||Thread.currentThread().isInterrupted()||System.nanoTime()>=deadline)throw new InterruptedIOException("Update stopped");}
 private void begin(long ms)throws IOException{if(cancelled)throw new InterruptedIOException();deadline=System.nanoTime()+ms*1000000L;timer=new Timer("little-update-deadline",true);timer.schedule(new TimerTask(){public void run(){cancel();}},ms);active();}
 private int timeout()throws IOException{active();return (int)Math.max(1,Math.min(15000,(deadline-System.nanoTime())/1000000L));}
 public void cancel(){cancelled=true;HttpURLConnection c=connection;if(c!=null)c.disconnect();InputStream in=input;if(in!=null)try{in.close();}catch(IOException ignored){}}
 @Override public void close(){if(timer!=null)timer.cancel();cancel();}
 private void disconnect(){InputStream in=input;input=null;if(in!=null)try{in.close();}catch(IOException ignored){}HttpURLConnection c=connection;connection=null;if(c!=null)c.disconnect();}
 private HttpURLConnection open(String url,boolean asset)throws Exception{
  for(int n=0;n<6;n++){active();if(asset?!UpdatePolicy.downloadHost(url):!UpdatePolicy.apiUrl(url))throw new SecurityException("Invalid origin");HttpURLConnection c=factory.open(new URL(url));connection=c;active();c.setConnectTimeout(timeout());c.setReadTimeout(timeout());c.setInstanceFollowRedirects(false);c.setUseCaches(false);c.setRequestProperty("User-Agent","QinglianLittle/1.5");c.setRequestProperty("Accept",asset?"application/octet-stream":"application/vnd.github+json");c.setRequestProperty("Accept-Encoding","identity");int code=c.getResponseCode();active();
   if(code==200){String enc=c.getHeaderField("Content-Encoding");if(enc!=null&&!"identity".equalsIgnoreCase(enc))throw new IOException("Encoded update response");return c;}
   if(asset&&(code==301||code==302||code==303||code==307||code==308)){String location=c.getHeaderField("Location");disconnect();if(location==null)throw new IOException();url=new URL(new URL(url),location).toString();continue;}
   throw new IOException("Update HTTP "+code);
  }throw new IOException("Too many redirects");
 }
 private String page(int page)throws Exception{HttpURLConnection c=open(UpdatePolicy.page(page),false);try{if(c.getContentLengthLong()>UpdatePolicy.MAX_JSON)throw new IOException("Large metadata");input=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[8192];for(;;){c.setReadTimeout(timeout());int n=input.read(b);active();if(n<0)break;if(n==0)throw new IOException();if(out.size()+n>UpdatePolicy.MAX_JSON)throw new IOException("Large metadata");out.write(b,0,n);}return new String(out.toByteArray(),StandardCharsets.UTF_8);}finally{disconnect();}}
 public UpdatePolicy.Release latest()throws Exception{begin(45000);try{UpdatePolicy.Release best=null;for(int p=1;p<=UpdatePolicy.MAX_PAGES;p++){UpdatePolicy.Page page=UpdatePolicy.parsePage(page(p));if(page.newest!=null&&(best==null||UpdatePolicy.compare(page.newest.version,best.version)>0))best=page.newest;if(page.count<UpdatePolicy.PAGE_SIZE){if(best==null)throw new IOException("No Little release");return best;}}throw new IOException("Release list exceeds scan limit");}finally{close();}}
 public void download(UpdatePolicy.Release release,File partial,Progress progress)throws Exception{begin(300000);try{HttpURLConnection c=open(release.url,true);long declared=c.getContentLengthLong();if(declared>=0&&declared!=release.size)throw new IOException("Length mismatch");input=c.getInputStream();MessageDigest hash=MessageDigest.getInstance("SHA-256");long done=0,last=0;try(FileOutputStream out=new FileOutputStream(partial)){byte[] b=new byte[32768];for(;;){c.setReadTimeout(timeout());int n=input.read(b);active();if(n<0)break;if(n==0)throw new IOException();done+=n;if(done>release.size||done>UpdatePolicy.MAX_APK)throw new IOException("Oversized APK");out.write(b,0,n);hash.update(b,0,n);long now=System.nanoTime();if(progress!=null&&now-last>=250000000L){last=now;progress.bytes(done,release.size);}}out.getFD().sync();}active();if(done!=release.size||!release.digest.equals(UpdatePolicy.hex(hash.digest())))throw new SecurityException("APK integrity mismatch");}finally{close();}}
}
