package io.ql.little;
import android.app.job.*;
import android.content.*;
import android.os.*;
import android.net.*;
import java.net.HttpURLConnection;
import java.net.Proxy;
import io.ql.little.core.*;
import java.util.*;

/** Persisted periodic subscription fetch only; never binds to or starts the VPN. */
public final class SubscriptionJob extends JobService {
 public static final int ID=1301;
 private final Handler main=new Handler(Looper.getMainLooper());
 private Run active;
 private static final class Run {
  final JobParameters params;final Store store;final List<SubscriptionUpdate.Task> tasks;
  final Download.Request request;final long deadline=SystemClock.elapsedRealtime()+240000L;
  volatile boolean stopped;Thread thread;int next;Runnable timeout;
  Run(JobParameters p,Store s,List<SubscriptionUpdate.Task> t,Network network){params=p;store=s;tasks=t;request=new Download.Request(url->(HttpURLConnection)network.openConnection(url,Proxy.NO_PROXY));}
 }
 public static boolean ensure(Context c,StoreData s){
  try{
   JobScheduler scheduler=(JobScheduler)c.getSystemService(JOB_SCHEDULER_SERVICE);
   if(scheduler==null)return !s.autoUpdate;
   boolean hasUrl=false;for(StoreData.Profile p:s.profiles)if(!p.url.isEmpty()){hasUrl=true;break;}
   if(!s.autoUpdate||!hasUrl){scheduler.cancel(ID);return true;}
   JobInfo old=scheduler.getPendingJob(ID);
   if(old!=null&&old.getExtras().getInt("hours")==s.autoHours&&old.getExtras().getBoolean("unmetered")==s.autoUnmetered&&old.getExtras().getInt("schema")==1)return true;
   return scheduler.schedule(plan(c,s))==JobScheduler.RESULT_SUCCESS;
  }catch(RuntimeException e){return false;}
 }
 public static JobInfo plan(Context c,StoreData s){
  // Hourly system checks avoid an early periodic window deferring due subscriptions a full interval.
  // due() gates actual network requests at 6/12/24h; extras deliberately contain no URLs/credentials.
  PersistableBundle extras=new PersistableBundle();extras.putInt("hours",s.autoHours);extras.putBoolean("unmetered",s.autoUnmetered);extras.putInt("schema",1);
  return new JobInfo.Builder(ID,new ComponentName(c,SubscriptionJob.class)).setPeriodic(3600000L).setRequiredNetworkType(s.autoUnmetered?JobInfo.NETWORK_TYPE_UNMETERED:JobInfo.NETWORK_TYPE_ANY).setPersisted(true).setExtras(extras).build();
 }
 @Override public boolean onStartJob(JobParameters p){
  if(active!=null)return false;
  try{
   Store s=Store.open(this);List<SubscriptionUpdate.Task> tasks=new ArrayList<>();long now=System.currentTimeMillis();
   for(StoreData.Profile profile:s.profiles)if(SubscriptionUpdate.due(s,profile,now))tasks.add(new SubscriptionUpdate.Task(s,profile));
   if(tasks.isEmpty()){ensure(this,s);return false;}
   tasks.sort((a,b)->Long.compare(last(s.find(a.id)),last(s.find(b.id))));
   ConnectivityManager cm=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
   Network network=Build.VERSION.SDK_INT>=28?p.getNetwork():cm.getActiveNetwork();
   NetworkCapabilities caps=network==null?null:cm.getNetworkCapabilities(network);
   if(caps==null||!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)||(s.autoUnmetered&&!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)))return false;
   Run r=new Run(p,s,tasks,network);active=r;r.timeout=()->{if(active==r){cancel();jobFinished(r.params,false);}};main.postDelayed(r.timeout,240000);next(r);return true;
  }catch(Exception e){return false;}
 }
 private static long last(StoreData.Profile p){return p.autoChecked>0?p.autoChecked:p.updated;}
 private void next(Run r){
  if(r!=active||r.stopped)return;
  if(r.next>=r.tasks.size()||SystemClock.elapsedRealtime()>=r.deadline){finish(r);return;}
  SubscriptionUpdate.Task task=r.tasks.get(r.next++);
  if(!SubscriptionUpdate.current(r.store,task)){main.post(()->next(r));return;}
  r.thread=new Thread(()->{
   SubscriptionUpdate.Result result;
   try{String raw=r.request.get(task.url,Math.min(45000L,Math.max(1L,r.deadline-SystemClock.elapsedRealtime())));result=SubscriptionUpdate.prepare(raw,task.allowInsecure);}catch(Exception e){result=SubscriptionUpdate.failed();}
   final SubscriptionUpdate.Result value=result;
   main.post(()->{
    if(r!=active||r.stopped)return;
    if(SubscriptionUpdate.apply(r.store,task,value,System.currentTimeMillis()))try{r.store.save();}catch(Exception ignored){finish(r);return;}
    next(r);
   });
  },"little-subscription-update");r.thread.setDaemon(true);r.thread.start();
 }
 private void finish(Run r){if(r!=active)return;active=null;r.stopped=true;if(r.timeout!=null)main.removeCallbacks(r.timeout);jobFinished(r.params,false);}
 private void cancel(){Run r=active;if(r==null)return;active=null;r.stopped=true;if(r.timeout!=null)main.removeCallbacks(r.timeout);if(r.thread!=null)r.thread.interrupt();Thread close=new Thread(r.request::cancel,"little-subscription-cancel");close.setDaemon(true);close.start();}
 @Override public boolean onStopJob(JobParameters p){cancel();return false;}
 @Override public void onDestroy(){cancel();super.onDestroy();}
}
