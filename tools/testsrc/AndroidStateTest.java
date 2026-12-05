import android.app.job.JobInfo;
import android.content.*;
import android.os.Looper;
import io.ql.little.SubscriptionJob;
import io.ql.little.core.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.concurrent.atomic.AtomicReference;

/** ART only: isolated synthetic files and JobInfo builders, never schedules a job or starts an app. */
public final class AndroidStateTest {
 static int checks;
 static void ok(boolean b,String m){checks++;if(!b)throw new AssertionError(m);}
 public static void main(String[] args)throws Exception{
  Looper.prepareMainLooper();File dir=new File(args[0],"synthetic-store-"+System.nanoTime());ok(dir.mkdir(),"fresh isolated directory");
  Context c=new ContextWrapper(null){@Override public File getFilesDir(){return dir;}@Override public Context getApplicationContext(){return this;}@Override public String getPackageName(){return "io.ql.little";}};
  Store s=Store.open(c);ok(s==Store.open(c),"UI and JobService share process owner");ok(!s.autoUpdate&&s.autoHours==24&&s.autoUnmetered,"default off");
  Store.Profile p=new Store.Profile();p.id="test";p.name="Synthetic";p.url="https://example.org/synthetic";p.raw="socks5://127.0.0.1:1080";p.revision=1;s.profiles.add(p);s.active=p.id;s.language="en";s.save();ok(s.changes==1,"change observer increment");
  Store snapshot=new Store(c);ok(snapshot!=s&&snapshot.profiles.size()==1&&snapshot.language.equals("en"),"VPN read snapshot loads saved data");
  s.autoUpdate=true;s.autoHours=12;s.autoUnmetered=false;s.autoRevision=5;s.excludedApps.add("com.example.synthetic");s.save();snapshot=new Store(c);ok(snapshot.autoUpdate&&snapshot.autoHours==12&&!snapshot.autoUnmetered&&snapshot.autoRevision==5,"settings persist on Android AtomicFile");
  ok(snapshot.excludedApps.equals(s.excludedApps)&&snapshot.excludedApps.contains("com.example.synthetic"),"app exclusions persist across VPN snapshot");s.excludedApps.add("invalid");boolean invalid=false;try{s.save();}catch(IOException e){invalid=true;}ok(invalid&&!s.excludedApps.contains("invalid")&&s.excludedApps.contains("com.example.synthetic"),"invalid exclusion write rolls back");
   String persisted=new String(Files.readAllBytes(new File(dir,"little-store.json").toPath()),StandardCharsets.UTF_8);
  for(int i=0;i<21;i++){Store.Profile x=new Store.Profile();x.id="overflow-"+i;s.profiles.add(x);}boolean rejected=false;try{s.save();}catch(IOException e){rejected=true;}ok(rejected,"oversize snapshot refused");ok(s.profiles.size()==1&&s.autoUpdate,"failed save restores shared in-memory state");ok(persisted.equals(new String(Files.readAllBytes(new File(dir,"little-store.json").toPath()),StandardCharsets.UTF_8)),"failed save preserves disk byte-for-byte");
  AtomicReference<Throwable> failure=new AtomicReference<>();Thread other=new Thread(()->{try{s.save();}catch(Throwable e){failure.set(e);}});other.start();other.join();ok(failure.get() instanceof IllegalStateException,"worker thread cannot write shared store");
  for(int h:new int[]{6,12,24})for(boolean wifi:new boolean[]{false,true}){s.autoHours=h;s.autoUnmetered=wifi;JobInfo job=SubscriptionJob.plan(c,s);ok(job.getId()==SubscriptionJob.ID&&job.isPeriodic()&&job.isPersisted(),"periodic persisted ID");ok(job.getService().getClassName().equals("io.ql.little.SubscriptionJob"),"subscription service only");ok(job.getIntervalMillis()==3600000L,"hourly wake with policy-gated download cadence");ok(job.getExtras().getInt("hours")==h&&job.getExtras().getBoolean("unmetered")==wifi,"requested cadence and network recorded");ok(job.getExtras().size()==3,"scheduler extras contain no subscription secrets");ok(job.getNetworkType()==(wifi?JobInfo.NETWORK_TYPE_UNMETERED:JobInfo.NETWORK_TYPE_ANY),"network constraint matches setting");}
  // Legacy AtomicFile backup recovery, in a second isolated directory.
  File legacy=new File(args[0],"synthetic-legacy-"+System.nanoTime());ok(legacy.mkdir(),"fresh legacy directory");Files.write(new File(legacy,"little-store.json.bak").toPath(),persisted.getBytes(StandardCharsets.UTF_8));Context old=new ContextWrapper(c){@Override public File getFilesDir(){return legacy;}};Store recovered=new Store(old);ok(recovered.profiles.size()==1&&recovered.autoUpdate,"legacy atomic backup restored");
  System.out.println("PASS "+checks+" Android state assertions; isolated synthetic AtomicFile/JobInfo only; no APK, scheduled job, real subscription or VPN");
 }
}
