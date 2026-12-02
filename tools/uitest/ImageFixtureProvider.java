package io.ghx.vpn.uitest;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.*;
/** Nonexported provider for synthetic files in this test package only. */
public final class ImageFixtureProvider extends ContentProvider {
 static volatile java.util.concurrent.CountDownLatch slowOpened;
 // ContentResolver routes read-only content URIs through typed opens on current Android.
 public android.content.res.AssetFileDescriptor openTypedAssetFile(Uri uri,String mime,android.os.Bundle opts,android.os.CancellationSignal signal)throws FileNotFoundException{
  if("slow.png".equals(uri.getLastPathSegment()))return openAssetFile(uri,"r",signal);
  return super.openTypedAssetFile(uri,mime,opts,signal);
 }
 public android.content.res.AssetFileDescriptor openAssetFile(Uri uri,String mode,android.os.CancellationSignal signal)throws FileNotFoundException{
  if(!"slow.png".equals(uri.getLastPathSegment()))return super.openAssetFile(uri,mode,signal);
  final java.util.concurrent.CountDownLatch stop=new java.util.concurrent.CountDownLatch(1);
  if(signal!=null)signal.setOnCancelListener(new android.os.CancellationSignal.OnCancelListener(){public void onCancel(){stop.countDown();}});
  if(slowOpened!=null)slowOpened.countDown();
  try{if(!stop.await(5,java.util.concurrent.TimeUnit.SECONDS))throw new FileNotFoundException("synthetic provider timed out");}
  catch(InterruptedException e){throw new FileNotFoundException("interrupted");}
  if(signal!=null)signal.throwIfCanceled();throw new FileNotFoundException("cancelled");
 }
 public boolean onCreate(){return true;}
 public String getType(Uri uri){return "image/png";}
 public Cursor query(Uri u,String[] p,String s,String[] a,String sort){return null;}
 public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
 public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
 public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
 public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
  String name=uri.getLastPathSegment();
  if(!"r".equals(mode)||!("valid.png".equals(name)||"rotate.jpg".equals(name)||"broken.png".equals(name)||"large.png".equals(name)))throw new FileNotFoundException();
  return ParcelFileDescriptor.open(new File(getContext().getCacheDir(),name),ParcelFileDescriptor.MODE_READ_ONLY);
 }
}
