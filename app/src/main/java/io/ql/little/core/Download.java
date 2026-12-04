package io.ql.little.core;
import java.net.*;
import java.io.*;
import java.util.zip.GZIPInputStream;
/** No background refresh, cookies, logs, global proxy or relaxed TLS verifier. */
public final class Download {
 private Download(){}
 public static URI validate(String s){try{URI u=new URI(s.trim());if(!("https".equalsIgnoreCase(u.getScheme())||"http".equalsIgnoreCase(u.getScheme()))||u.getHost()==null||u.getUserInfo()!=null||u.getFragment()!=null)throw new Exception();return u;}catch(Exception e){throw new IllegalArgumentException("请输入完整 HTTP(S) 订阅地址；不支持 userinfo 或 fragment");}}
 public static String get(String url)throws IOException{
  URI uri=validate(url);for(int redirect=0;redirect<6;redirect++){
   HttpURLConnection c=(HttpURLConnection)uri.toURL().openConnection(Proxy.NO_PROXY);c.setConnectTimeout(15000);c.setReadTimeout(20000);c.setInstanceFollowRedirects(false);c.setRequestProperty("User-Agent","QinglianLittle/1.1");c.setRequestProperty("Accept-Encoding","gzip");
   try{int code=c.getResponseCode();if(code==301||code==302||code==303||code==307||code==308){String location=c.getHeaderField("Location");if(location==null)throw new IOException("重定向缺少地址");URI next=validate(uri.resolve(location).toString());if(uri.getScheme().equalsIgnoreCase("https")&&!next.getScheme().equalsIgnoreCase("https"))throw new IOException("拒绝 HTTPS 降级为 HTTP");uri=next;continue;}
    if(code!=200)throw new IOException("订阅服务器返回 HTTP "+code);if(c.getContentLengthLong()>Importer.MAX_BYTES)throw new IOException("订阅超过 2 MiB 上限");
    String enc=c.getHeaderField("Content-Encoding");try(InputStream in="gzip".equalsIgnoreCase(enc)?new GZIPInputStream(c.getInputStream()):c.getInputStream()){return Store.read(in,Importer.MAX_BYTES);}
   }finally{c.disconnect();}
  }throw new IOException("重定向次数过多");
 }
}
