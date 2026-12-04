package io.ql.little;
import android.app.*;
import android.content.*;
import android.net.*;
import android.os.*;
import io.ql.little.core.*;
import io.ql.little.sub.Json;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Dedicated :vpn process; no boot receiver, auto-reconnect, tests, or background start. */
public final class TunnelService extends VpnService {
 public static final String START="io.ql.little.START", STOP="io.ql.little.STOP", STATUS="io.ql.little.STATUS";
 public static final int QUERY=1;
 private final Handler main=new Handler(Looper.getMainLooper());
 private final Messenger messenger=new Messenger(new Handler(Looper.getMainLooper()){
  @Override public void handleMessage(Message m){if(m.what==QUERY&&m.replyTo!=null){Message out=Message.obtain(null,QUERY);Bundle b=new Bundle();b.putString("state",state);b.putString("error",error);b.putString("label",label);b.putLong("since",since);out.setData(b);try{m.replyTo.send(out);}catch(RemoteException ignored){}}}
 });
 private volatile String state="idle",error="",label="";private volatile long since;
 private boolean terminateScheduled;
 private volatile Thread worker;private volatile LeafBridge.Api api;private ParcelFileDescriptor tun;
 private final AtomicBoolean cancelled=new AtomicBoolean();private int generation;private short runtime=1;private boolean foreground,closing;
 @Override public void onCreate(){super.onCreate();error=getSharedPreferences("vpn-status",MODE_PRIVATE).getString("last-error","");}
 @Override public IBinder onBind(Intent intent){if(intent!=null&&STATUS.equals(intent.getAction()))return messenger.getBinder();return super.onBind(intent);}
 @Override public int onStartCommand(Intent intent,int flags,int startId){
  if(intent==null){stopSelf();return START_NOT_STICKY;}
  if(STOP.equals(intent.getAction())){stopTunnel("");return START_NOT_STICKY;}
  if(!START.equals(intent.getAction()))return START_NOT_STICKY;
  if(!state.equals("idle")||terminateScheduled)return START_NOT_STICKY;
  state="starting";error="";cancelled.set(false);closing=false;int token=++generation;runtime=(short)(runtime==32767?1:runtime+1);
  try{showNotification("正在启动");String config=intent.getStringExtra("config");label=intent.getStringExtra("label");if(label==null)label="已选节点";
   if(android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE)!=4096)throw new IllegalArgumentException("当前 Little 仅验证 4 KiB 内存页设备，16 KiB 暂未开放");
    if(config==null||config.length()>65536)throw new IllegalArgumentException("节点配置过大或无效");
   if(VpnService.prepare(this)!=null)throw new IllegalStateException("尚未取得 VPN 授权");
   ConnectivityManager cm=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
   for(Network net:cm.getAllNetworks()){NetworkCapabilities nc=cm.getNetworkCapabilities(net);if(nc!=null&&nc.hasTransport(NetworkCapabilities.TRANSPORT_VPN))throw new IllegalStateException("请先手动断开其它 VPN，Little 不会抢占连接");}
   Builder b=new Builder().setSession("轻连 Little").setMtu(1500).addAddress("172.29.0.1",30).addRoute("0.0.0.0",0);
   Map<String,Object> parsed=Json.parseObject(config);Map<?,?> dns=(Map<?,?>)parsed.get("dns");String dnsIp=String.valueOf(((List<?>)dns.get("servers")).get(0));b.addDnsServer(dnsIp);
   // Excluding ONLY our own UID is the official Android loop-prevention mechanism.
   // Do not allowFamily(AF_INET6): Android blocks unconfigured IPv6, preventing leakage.
   b.addDisallowedApplication(getPackageName());b.setBlocking(false);if(Build.VERSION.SDK_INT>=29)b.setMetered(false);
   PendingIntent ui=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);b.setConfigureIntent(ui);
   tun=b.establish();if(tun==null)throw new IllegalStateException("系统未建立 VPN 接口");
   // Transfer a duplicate to Leaf; retain the Java descriptor only for emergency cleanup.
   ParcelFileDescriptor dup=ParcelFileDescriptor.dup(tun.getFileDescriptor());int fd=dup.detachFd();
   List<Object> inbounds=new ArrayList<>();inbounds.add(Data.obj("tag","tun","protocol","tun","settings",Data.obj("fd",fd,"auto",false,"mtu",1500,"tun2socks","smoltcp")));parsed.put("inbounds",inbounds);
   final String nativeConfig=Data.json(parsed);final short id=runtime;
   worker=new Thread(()->{
    boolean entered=false;int code=-1;
    try{api=LeafBridge.load(getApplicationInfo().nativeLibraryDir);if(cancelled.get())return;entered=true;code=api.leaf_run_with_config_string(id,nativeConfig);}
    catch(Throwable e){code=-2;}
    finally{
     // Leaf takes ownership once entered. On a loader/cancellation failure Java still owns fd.
     if(!entered)try{ParcelFileDescriptor.adoptFd(fd).close();}catch(Exception ignored){}
     final int result=code;main.post(()->{if(token!=generation)return;worker=null;finishTunnel(cancelled.get()?"":("内核已退出（代码 "+result+"）"));});
    }
   },"little-core");worker.start();monitorStart(token,SystemClock.elapsedRealtime()+15000);
  }catch(Exception e){finishTunnel(e instanceof IllegalStateException||e instanceof IllegalArgumentException?e.getMessage():"建立 VPN 失败，请检查系统授权");}
  return START_NOT_STICKY;
 }
 private void monitorStart(int token,long deadline){
  new Thread(()->{boolean ready=false;try{if(api!=null)ready=LeafBridge.ready(api,runtime);}catch(Throwable ignored){}final boolean ok=ready;
   main.post(()->{if(token!=generation||!state.equals("starting"))return;if(cancelled.get())return;if(ok){state="connected";since=SystemClock.elapsedRealtime();showNotification("隧道运行中 · "+label);}else if(SystemClock.elapsedRealtime()>deadline)stopTunnel("内核启动超时");else main.postDelayed(()->monitorStart(token,deadline),150);});
  },"little-ready").start();
 }
 private void stopTunnel(String why){
  if(state.equals("idle")){if(!why.isEmpty())error=why;stopSelf();return;}
  if(closing)return;closing=true;cancelled.set(true);error=why;state="stopping";showNotification("正在断开");final int token=generation;final short id=runtime;
  // A queued stop can arrive before runtime registration. Retry until it appears or exits.
  new Thread(()->{long end=SystemClock.elapsedRealtime()+5000;while(worker!=null&&SystemClock.elapsedRealtime()<end){try{if(api!=null)api.leaf_shutdown(id);}catch(Throwable ignored){}try{Thread.sleep(50);}catch(InterruptedException e){break;}}
   main.post(()->{if(token!=generation)return;if(worker==null)finishTunnel(error);else{closeTun();removeNotification();stopSelf();android.os.Process.killProcess(android.os.Process.myPid());}});
  },"little-stop").start();
  // A native deadlock cannot keep the VPN interface alive indefinitely.
  main.postDelayed(()->{if(token==generation&&state.equals("stopping")&&worker!=null){closeTun();removeNotification();stopSelf();android.os.Process.killProcess(android.os.Process.myPid());}},6000);
 }
 private void closeTun(){if(tun!=null){try{tun.close();}catch(Exception ignored){}tun=null;}}
 private void finishTunnel(String why){closeTun();state="stopping";since=0;if(why!=null&&!why.isEmpty())error=why;closing=false;removeNotification();
  // A C startup error can occur before tun takes ownership; never close an fd twice.
  // End only this dedicated process after EVERY session so the OS reclaims any unowned fd.
  getSharedPreferences("vpn-status",MODE_PRIVATE).edit().putString("last-error",error).commit();
  if(!terminateScheduled){terminateScheduled=true;main.postDelayed(()->{stopSelf();android.os.Process.killProcess(android.os.Process.myPid());},250);}
 }
 private void removeNotification(){if(foreground){stopForeground(true);foreground=false;}}
 private void showNotification(String text){
  NotificationManager nm=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);if(Build.VERSION.SDK_INT>=26)nm.createNotificationChannel(new NotificationChannel("little_vpn","Little 连接状态",NotificationManager.IMPORTANCE_LOW));
  Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,"little_vpn"):new Notification.Builder(this);
  PendingIntent ui=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,TunnelService.class).setAction(STOP),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  b.setSmallIcon(R.drawable.ic_little).setContentTitle("轻连 Little").setContentText(text).setOngoing(true).setContentIntent(ui).addAction(new Notification.Action.Builder(R.drawable.ic_little,"断开",stop).build());
  if(!foreground){if(Build.VERSION.SDK_INT>=34)startForeground(11,b.build(),android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);else startForeground(11,b.build());foreground=true;}else nm.notify(11,b.build());
 }
 @Override public void onRevoke(){stopTunnel("VPN 授权已撤销");}
 @Override public void onDestroy(){cancelled.set(true);closeTun();if(worker!=null)android.os.Process.killProcess(android.os.Process.myPid());super.onDestroy();}
}
