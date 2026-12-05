package io.ql.little.core;
import android.content.Context;
import android.os.Looper;
import android.util.AtomicFile;
import java.io.*;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;

/** UI and JobService share one main-thread writer; :vpn only takes locked snapshots. */
public final class Store extends StoreData {
 private static Store shared;
 private final AtomicFile file;private final File lockFile;private boolean writeFault;
 public long changes;
 public static synchronized Store open(Context c)throws IOException{
  if(Looper.myLooper()!=Looper.getMainLooper())throw new IllegalStateException("Store owner must use main thread");
  if(shared==null)shared=new Store(c.getApplicationContext());return shared;
 }
 public Store(Context c)throws IOException{file=new AtomicFile(new File(c.getFilesDir(),"little-store.json"));lockFile=new File(c.getFilesDir(),"little-store.lock");load();}
 private void load()throws IOException{
  try(RandomAccessFile guard=new RandomAccessFile(lockFile,"rw");FileLock lock=guard.getChannel().lock()){
   if(!file.getBaseFile().exists()&&!new File(file.getBaseFile()+".bak").exists()){decode("{\"profiles\":[]}");return;}
   try(InputStream in=file.openRead()){decode(read(in,24*1024*1024));}
  }
 }
 public void save()throws IOException{
  if(Looper.myLooper()!=Looper.getMainLooper())throw new IllegalStateException("Store writes must use main thread");
  if(writeFault)throw new IOException("无法读取本地配置；为保护原数据已停止写入");
  try{
   byte[] bytes=encode();
   try(RandomAccessFile guard=new RandomAccessFile(lockFile,"rw");FileLock lock=guard.getChannel().lock()){
    FileOutputStream out=null;try{out=file.startWrite();out.write(bytes);file.finishWrite(out);}catch(IOException e){if(out!=null)file.failWrite(out);throw e;}
   }
  }catch(IOException e){try{load();}catch(IOException restore){writeFault=true;e.addSuppressed(restore);}throw e;}finally{changes++;}
 }
 public static String read(InputStream in,int limit)throws IOException{
  ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();if(out.size()+n>limit)throw new IOException("内容超过大小上限");out.write(b,0,n);}return new String(out.toByteArray(),StandardCharsets.UTF_8);
 }
}
