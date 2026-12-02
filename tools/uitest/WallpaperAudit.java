package io.ghx.vpn.uitest;
import android.content.Context;
import android.graphics.*;
import android.media.ExifInterface;
import android.net.Uri;
import io.ghx.vpn.ui.*;
import java.io.*;
import java.security.MessageDigest;
import java.util.Arrays;
/** All reads/writes are in io.ghx.vpn.uitest, never the installed app or user images. */
final class WallpaperAudit {
 static int checks;
 static RenderAudit reporter;
 static void step(String message){if(reporter!=null)reporter.progress("Wallpaper: "+message);}
 static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);step("PASS "+message);}
 static Uri uri(String name){return Uri.parse("content://io.ghx.vpn.uitest.images/"+name);}
 static byte[] digest(File file)throws Exception{
  MessageDigest md=MessageDigest.getInstance("SHA-256");try(InputStream in=new FileInputStream(file)){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1)md.update(b,0,n);}return md.digest();
 }
 static int run(Context c, boolean asynchronous)throws Exception{
  checks=0;step("creating synthetic fixtures");
   File orphan=new File(c.getCacheDir(),"wallpaper-import-audit-orphan.image");try(FileOutputStream out=new FileOutputStream(orphan)){out.write(1);}
   Bitmap bitmap=Bitmap.createBitmap(320,240,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(bitmap);Paint p=new Paint();
  for(int y=0;y<240;y+=20){p.setColor(y%40==0?0xff2373bf:0xffd3a3e9);canvas.drawRect(0,y,320,y+20,p);}
  File original=new File(c.getCacheDir(),"valid.png");try(FileOutputStream out=new FileOutputStream(original)){bitmap.compress(Bitmap.CompressFormat.PNG,100,out);}
  File jpeg=new File(c.getCacheDir(),"rotate.jpg");try(FileOutputStream out=new FileOutputStream(jpeg)){bitmap.compress(Bitmap.CompressFormat.JPEG,90,out);}bitmap.recycle();
  step("setting EXIF fixture");ExifInterface exif=new ExifInterface(jpeg.getAbsolutePath());exif.setAttribute(ExifInterface.TAG_ORIENTATION,"6");exif.setAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION,"synthetic-private-metadata");exif.saveAttributes();
  File broken=new File(c.getCacheDir(),"broken.png");try(FileOutputStream out=new FileOutputStream(broken)){out.write(new byte[]{1,2,3,4});}
  File large=new File(c.getCacheDir(),"large.png");try(RandomAccessFile out=new RandomAccessFile(large,"rw")){out.setLength(WallpaperPolicy.MAX_BYTES+1);}
  WallpaperStore.reset(c);check(!WallpaperStore.custom(c),"reset starts default");byte[] sourceDigest=digest(original);
  WallpaperStore.importImage(c,uri("valid.png"),new WallpaperStore.ImportRequest());check(WallpaperStore.custom(c),"successful private copy");
  check(!orphan.exists(),"orphan from interrupted previous process removed");
   File saved=new File(c.getFilesDir(),"appearance-wallpaper.png");byte[] validDigest=digest(saved);String sig=WallpaperStore.signature(c);
   if(asynchronous) {
    final Context context=c; final WallpaperStore.ImportRequest slow=new WallpaperStore.ImportRequest();
   final java.util.concurrent.atomic.AtomicBoolean slowFailed=new java.util.concurrent.atomic.AtomicBoolean();
   ImageFixtureProvider.slowOpened=new java.util.concurrent.CountDownLatch(1);
   java.util.concurrent.Future<?> worker=WallpaperStore.IMPORTS.submit(new Runnable(){public void run(){
    try{WallpaperStore.importImage(context,uri("slow.png"),slow);}catch(Exception expected){slowFailed.set(true);}
   }});
   check(ImageFixtureProvider.slowOpened.await(3,java.util.concurrent.TimeUnit.SECONDS),"slow provider entered");
   java.util.concurrent.Future<Bitmap> backdrop=WallpaperStore.WORKER.submit(new java.util.concurrent.Callable<Bitmap>(){public Bitmap call(){return WallpaperStore.backdrop(context,true,0xff3d7eff);}});
   check(backdrop.get(3,java.util.concurrent.TimeUnit.SECONDS)!=null,"provider does not stall existing backdrop");
   final java.util.concurrent.CountDownLatch cancelReturned=new java.util.concurrent.CountDownLatch(1);
   new android.os.Handler(android.os.Looper.getMainLooper()).post(new Runnable(){public void run(){slow.cancel();cancelReturned.countDown();}});
   check(cancelReturned.await(2,java.util.concurrent.TimeUnit.SECONDS),"main-thread cancellation returns promptly");
   worker.get(3,java.util.concurrent.TimeUnit.SECONDS);check(slowFailed.get(),"blocked provider cancellation rejects import");
   check(Arrays.equals(validDigest,digest(saved))&&sig.equals(WallpaperStore.signature(c)),"in-progress cancellation preserves wallpaper and settings");
    }
  for(String name:new String[]{"broken.png","large.png"}){
   boolean failed=false;try{WallpaperStore.importImage(c,uri(name),new WallpaperStore.ImportRequest());}catch(Exception expected){failed=true;}
   check(failed,"reject invalid or excessive image");check(Arrays.equals(validDigest,digest(saved)),"failure preserves previous image");check(sig.equals(WallpaperStore.signature(c)),"failure preserves settings");
  }
  WallpaperStore.ImportRequest cancelled=new WallpaperStore.ImportRequest();cancelled.cancel();boolean rejected=false;
  try{WallpaperStore.importImage(c,uri("valid.png"),cancelled);}catch(Exception expected){rejected=true;}
  check(rejected&&Arrays.equals(validDigest,digest(saved)),"cancel leaves image unchanged");
  rejected=false;try{WallpaperStore.importImage(c,Uri.fromFile(original),new WallpaperStore.ImportRequest());}catch(Exception expected){rejected=true;}
  check(rejected,"non-content URI rejected");
  WallpaperStore.importImage(c,uri("rotate.jpg"),new WallpaperStore.ImportRequest());Bitmap rotated=BitmapFactory.decodeFile(saved.getAbsolutePath());
  check(rotated.getWidth()==240&&rotated.getHeight()==320,"EXIF rotation normalized");rotated.recycle();
  try(InputStream in=new FileInputStream(saved)){check(new ExifInterface(in).getAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION)==null,"private metadata not copied");}
  Bitmap sharp=WallpaperStore.backdrop(c,true,0xff3d7eff);check(sharp!=null,"sharp image renders");
  WallpaperStore.transparency(c,35);String appearance=WallpaperStore.signature(c);WallpaperStore.transparency(c,100);check(!appearance.equals(WallpaperStore.signature(c)),"transparency refreshes appearance");
   check(WallpaperStore.backdrop(c,true,0xff3d7eff)==sharp,"transparency does not decode or blur image again");
   WallpaperStore.aero(c,false);check(WallpaperStore.backdrop(c,true,0xff3d7eff)==sharp,"card style does not duplicate image cache");
   WallpaperStore.transparency(c,-5);check(WallpaperStore.transparency(c)==0,"negative transparency clamped");WallpaperStore.transparency(c,105);check(WallpaperStore.transparency(c)==100,"high transparency clamped");
  WallpaperStore.reset(c);check(!WallpaperStore.custom(c)&&!saved.exists(),"reset removes only app copy");check(Arrays.equals(sourceDigest,digest(original)),"source remains byte identical");
  String[] names=c.getCacheDir().list();if(names!=null)for(String name:names)check(!name.startsWith("wallpaper-import-"),"temporary files cleaned");
  WallpaperStore.aero(c,true);WallpaperStore.transparency(c,35);WallpaperStore.importImage(c,uri("valid.png"),new WallpaperStore.ImportRequest());
  return checks;
 }
}
