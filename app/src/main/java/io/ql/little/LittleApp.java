package io.ql.little;
import android.app.Application;
import android.content.pm.*;
import android.os.Build;
import io.ql.little.core.Data;
public final class LittleApp extends Application {
 public static final String CERT="0a9a6adfe1f9d72ea7acb819dbfb84723c427b10ab3128f7fff8517388eec951";
 @Override public void onCreate(){super.onCreate();try{
  PackageInfo p=getPackageManager().getPackageInfo(getPackageName(),Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES);
  Signature[] signatures=Build.VERSION.SDK_INT>=28?p.signingInfo.getApkContentsSigners():p.signatures;
  if(!getPackageName().equals("io.ql.little")||signatures.length!=1||!Data.hex(Data.digest(signatures[0].toByteArray())).equals(CERT))throw new SecurityException("Little 签名校验失败");
 }catch(Exception e){throw new SecurityException("Little 签名校验失败",e);}}
}
