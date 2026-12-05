package io.ql.little.core;
import io.ql.little.sub.Node;
import java.util.*;

/** No network or Android dependencies. Results apply only to an unchanged opted-in snapshot. */
public final class SubscriptionUpdate {
 private SubscriptionUpdate(){}
 public static final class Task {
  public final String id,url;public final int revision,hours;public final long settingRevision;
  public final boolean unmetered,allowInsecure;
  public Task(StoreData s,StoreData.Profile p){id=p.id;url=p.url;revision=p.revision;hours=s.autoHours;settingRevision=s.autoRevision;unmetered=s.autoUnmetered;allowInsecure=s.allowInsecure;}
 }
 public static final class Result {
  public final String raw,status;public final Set<String> keys;
  private Result(String raw,String status,Set<String> keys){this.raw=raw;this.status=status;this.keys=keys;}
 }
 public static boolean due(StoreData s,StoreData.Profile p,long now){
  if(!s.autoUpdate||p.url.isEmpty())return false;
  long last=p.autoChecked>0?p.autoChecked:p.updated,interval=s.autoHours*3600000L;
  // A clock rollback is allowed one check; its saved timestamp restores normal pacing.
  return last<=0||now<last||now-last>=interval;
 }
 public static boolean current(StoreData s,Task task){
  StoreData.Profile p=s.find(task.id);return s.autoUpdate&&s.autoRevision==task.settingRevision&&s.autoHours==task.hours&&s.autoUnmetered==task.unmetered&&s.allowInsecure==task.allowInsecure&&p!=null&&p.url.equals(task.url)&&p.revision==task.revision;
 }
 public static Result prepare(String raw,boolean allow){
  Importer.Result parsed=Importer.parse(raw);Set<String> keys=new HashSet<>();
  for(Node n:parsed.nodes)if(TunnelConfig.reason(n,allow).isEmpty())keys.add(LeafConfig.key(n));
  // Never silently replace a working list with empty/partially malformed/all-unusable data.
  if(parsed.invalid>0||keys.isEmpty())return new Result(null,"review",Collections.emptySet());
  return new Result(raw,"updated",keys);
 }
 public static Result failed(){return new Result(null,"failed",Collections.emptySet());}
 public static boolean apply(StoreData s,Task task,Result result,long now){
  if(!current(s,task))return false;
  StoreData.Profile p=s.find(task.id);p.autoChecked=now;
  if(result.raw==null){p.autoResult=result.status;return true;}
  boolean changed=!p.raw.equals(result.raw);p.autoResult=changed?"updated":"unchanged";
  if(changed){p.raw=result.raw;p.revision++;if(p.id.equals(s.active)&&!result.keys.contains(s.selected))s.selected="";}
  p.updated=now;return true;
 }
 public static String status(String value){
  if("updated".equals(value))return "已自动更新";
  if("unchanged".equals(value))return "已检查，无变化";
  if("review".equals(value))return "需手动更新确认，已保留旧节点";
  if("failed".equals(value))return "更新失败，已保留旧节点";
  return "尚未自动检查";
 }
}
