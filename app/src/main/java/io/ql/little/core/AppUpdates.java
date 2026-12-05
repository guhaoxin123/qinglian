package io.ql.little.core;
import android.app.*;
import android.content.*;
import android.os.*;
import io.ql.little.UpdateActivity;
import java.io.*;
/** Only checks when the home Activity is resumed; no boot job, APK auto-download or silent install. */
public final class AppUpdates {
 private AppUpdates(){}
 private static SharedPreferences prefs(Context c){return c.getSharedPreferences("little-app-updates",Context.MODE_PRIVATE);}
 public static boolean enabled(Context c){return prefs(c).getBoolean("enabled",true);}
 public static boolean enabled(Context c,boolean v){return prefs(c).edit().putBoolean("enabled",v).commit();}
 public static String current(Context c)throws Exception{return c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;}
 public static void attempted(Context c){prefs(c).edit().putLong("attempt",System.currentTimeMillis()).commit();}
 public static final class AutoCheck {
  private final Activity activity;private final Handler ui=new Handler(Looper.getMainLooper());private Request task;private AlertDialog dialog;
  public AutoCheck(Activity a){activity=a;}
  public void resume(){long now=System.currentTimeMillis();if(task!=null||!UpdatePolicy.due(enabled(activity),prefs(activity).getLong("attempt",0),now))return;if(!prefs(activity).edit().putLong("attempt",now).commit())return;final Request request=new Request();task=request;
   Thread worker=new Thread(()->{try{final UpdatePolicy.Release found=request.latest();if(UpdatePolicy.compare(found.version,current(activity))<=0)return;ui.post(()->{if(task!=request||!enabled(activity)||activity.isFinishing()||activity.isDestroyed())return;dialog=new AlertDialog.Builder(activity).setTitle(I18n.t("发现 Little 新版：")+found.version).setMessage(I18n.t("来自 Little 专属 GitHub 发行通道，可能为预发布。查看后确认下载；不会自动安装或开启 VPN。")).setNegativeButton(I18n.t("稍后"),null).setPositiveButton(I18n.t("查看更新"),(d,w)->activity.startActivity(new Intent(activity,UpdateActivity.class))).show();});}catch(Exception ignored){}finally{request.cancel();}},"little-auto-update-check");worker.setDaemon(true);worker.start();
  }
  public void pause(){Request r=task;task=null;ui.removeCallbacksAndMessages(null);if(dialog!=null){dialog.dismiss();dialog=null;}if(r!=null)r.cancelAsync();}
 }
 public static final class Request {
  private final UpdateRequest network=new UpdateRequest();private volatile boolean stopped;
  public void cancel(){stopped=true;network.close();}
  public void cancelAsync(){stopped=true;Thread t=new Thread(network::close,"little-update-cancel");t.setDaemon(true);t.start();}
  private void active()throws IOException{if(stopped||Thread.currentThread().isInterrupted())throw new InterruptedIOException();}
  public UpdatePolicy.Release latest()throws Exception{active();return network.latest();}
  public File cached(Context c,String name,UpdatePolicy.Release release)throws Exception{active();File f=UpdateCache.retain(UpdateCache.directory(c.getCacheDir()),name);try{UpdateCache.verifyBytes(f,release);active();SignatureGuard.verifyUpdate(c,f,release);active();return f;}finally{UpdateCache.release(f);}}
  public File download(Context c,UpdatePolicy.Release release,UpdateRequest.Progress progress)throws Exception{active();try(UpdateCache.Download slot=UpdateCache.reserve(UpdateCache.directory(c.getCacheDir()),release)){if(!slot.reuseOrRepair(release)){network.download(release,slot.partial,progress);active();SignatureGuard.verifyUpdate(c,slot.partial,release);active();slot.publish();}else{active();SignatureGuard.verifyUpdate(c,slot.file,release);}active();slot.ready();return slot.file;}}
 }
}
