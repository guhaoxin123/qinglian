package io.ql.little;
import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.*;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import io.ql.little.core.*;
import io.ql.little.sub.Node;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import static io.ql.little.core.I18n.t;

/** Native Views only. Opt-in subscription jobs; no telemetry or automatic APK/VPN starts. */
public final class MainActivity extends Activity {
 private static final int GREEN=0xff168c75,INK=0xff172e2a,MUTED=0xff64756f,BG=0xfff5f8f7;
 private final Handler main=new Handler(Looper.getMainLooper());
 private final ExecutorService io=Executors.newSingleThreadExecutor();
 private AppUpdates.AutoCheck appUpdates;private DiagnosticUi diagnostics;private Store store;private boolean busy,destroyed,bound,ready;private int tab,page;private String query="",state="unknown",error="",runningLabel="",pendingConfig,pendingLabel;private long since;
 private LinearLayout root,body;private TextView status,detail,activityNotice;private Button connect;private Messenger remote;
 private Importer.Result cached;private String cacheId="";private int cacheRevision;private long seenChanges;
 private final Messenger reply=new Messenger(new Handler(Looper.getMainLooper()){@Override public void handleMessage(Message m){if(m.what!=TunnelService.QUERY)return;Bundle b=m.getData();if(diagnostics!=null)diagnostics.status(b);state=b.getString("state","idle");error=b.getString("error","");runningLabel=b.getString("label","");since=b.getLong("since");ready=true;updateStatus();}});
 private final ServiceConnection connection=new ServiceConnection(){
  public void onServiceConnected(ComponentName n,IBinder b){remote=new Messenger(b);queryStatus();}
  public void onServiceDisconnected(ComponentName n){remote=null;if(diagnostics!=null)diagnostics.disconnected();ready=false;state="unknown";error="正在重新读取服务状态…";updateStatus();}
 };
 private final Runnable tick=new Runnable(){public void run(){if(destroyed)return;queryStatus();if(store!=null&&!busy&&seenChanges!=store.changes)render();main.postDelayed(this,1000);}};
 @Override public void onCreate(Bundle stateBundle){super.onCreate(stateBundle);diagnostics=new DiagnosticUi(this);appUpdates=new AppUpdates.AutoCheck(this);
  if(Build.VERSION.SDK_INT>=35)getWindow().setDecorFitsSystemWindows(false);
  try{store=Store.open(this);SubscriptionJob.ensure(this,store);}catch(Exception e){new AlertDialog.Builder(this).setTitle(t("无法读取数据")).setMessage(t("本地配置没有被修改。请保留数据并反馈问题。")).setPositiveButton(t("关闭"),(d,w)->finish()).setCancelable(false).show();return;}
  if(stateBundle!=null){tab=stateBundle.getInt("tab",0);}
  render();bound=bindService(new Intent(this,TunnelService.class).setAction(TunnelService.STATUS),connection,BIND_AUTO_CREATE);
 }
 @Override protected void onStart(){super.onStart();if(store!=null)main.post(tick);}
 @Override protected void onResume(){super.onResume();if(store!=null)appUpdates.resume();}
 @Override protected void onPause(){if(appUpdates!=null)appUpdates.pause();super.onPause();}
 @Override protected void onStop(){main.removeCallbacks(tick);if(diagnostics!=null)diagnostics.pause();super.onStop();}
 @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);out.putInt("tab",tab);}
 @Override protected void onDestroy(){destroyed=true;if(diagnostics!=null)diagnostics.destroy();main.removeCallbacksAndMessages(null);io.shutdownNow();if(bound)unbindService(connection);super.onDestroy();}
 private int dp(int v){return (int)(getResources().getDisplayMetrics().density*v+0.5f);}
 private TextView text(String s,int size,int color){TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);v.setPadding(0,dp(5),0,dp(5));return v;}
 private LinearLayout column(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
 private Button button(String s,Runnable click){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setOnClickListener(v->click.run());return b;}
 private LinearLayout card(){LinearLayout v=column();v.setPadding(dp(16),dp(12),dp(16),dp(12));GradientDrawable bg=new GradientDrawable();bg.setColor(Color.WHITE);bg.setCornerRadius(dp(18));v.setBackground(bg);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(0,dp(8),0,dp(8));v.setLayoutParams(p);body.addView(v);return v;}
 private void title(LinearLayout v,String s){TextView t=text(s,18,INK);t.setTypeface(null,Typeface.BOLD);v.addView(t);}
 private void render(){if(destroyed||store==null)return;I18n.setLanguage(store.language);seenChanges=store.changes;status=null;detail=null;connect=null;activityNotice=null;
  root=column();root.setBackgroundColor(BG);root.setPadding(dp(20),dp(8),dp(20),dp(8));setContentView(root);
  root.setOnApplyWindowInsetsListener((v,insets)->{if(Build.VERSION.SDK_INT>=30){android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.ime());v.setPadding(dp(20)+bars.left,dp(8)+bars.top,dp(20)+bars.right,dp(8)+bars.bottom);}return insets;});root.requestApplyInsets();
  TextView brand=text(t("轻连  Little"),28,INK);brand.setTypeface(null,Typeface.BOLD);root.addView(brand);root.addView(text(t("轻装上阵 · 核心内置"),12,MUTED));
  ScrollView scroll=new ScrollView(this);scroll.setFillViewport(false);body=column();scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
  LinearLayout nav=new LinearLayout(this);String[] names={t("连接"),t("节点"),t("订阅"),t("设置")};for(int i=0;i<names.length;i++){final int index=i;Button b=button(names[i],()->{tab=index;page=0;query="";render();});b.setTextColor(i==tab?GREEN:MUTED);nav.addView(b,new LinearLayout.LayoutParams(0,dp(54),1));}root.addView(nav);
  switch(tab){case 0:home();break;case 1:nodes();break;case 2:subscriptions();break;default:settings();}
 }
 private Importer.Result nodesForCurrent(){Store.Profile p=store.current();if(p==null)return null;if(cached==null||!cacheId.equals(p.id)||cacheRevision!=p.revision){cached=Importer.parse(p.raw);cacheId=p.id;cacheRevision=p.revision;}return cached;}
 private Node selected(){Importer.Result r=nodesForCurrent();if(r!=null)for(Node n:r.nodes)if(LeafConfig.key(n).equals(store.selected))return n;return null;}
 private void home(){LinearLayout c=card();status=text(t("读取状态…"),25,GREEN);status.setTypeface(null,Typeface.BOLD);detail=text("",14,MUTED);c.addView(status);c.addView(detail);connect=button(t("连接"),this::connectionClick);c.addView(connect);
  LinearLayout current=card();title(current,t("当前节点"));Node n=null;try{n=selected();}catch(Exception ignored){}current.addView(text(n==null?t("尚未选择节点"):n.name,18,INK));Store.Profile p=store.current();current.addView(text(p==null?t("先添加订阅或导入节点"):p.name,13,MUTED));if(TunnelConfig.requestsInsecure(n)&&store.allowInsecure)current.addView(text(t("警告：此节点不校验证书，可能遭到中间人攻击。"),13,0xffb3261e));current.addView(button(t("选择节点"),()->{tab=1;render();}));
  LinearLayout tests=card();title(tests,t("网络检测"));tests.addView(button(t("节点下载测速"),()->diagnostics.start(true)));tests.addView(button(t("节点出口 IP 检测"),()->diagnostics.start(false)));tests.addView(text(t("只检测当前已连接节点；手动开始，结果不保存。"),13,MUTED));
   LinearLayout note=card();note.addView(text(t("全局代理 · 可选局域网直连 / 应用排除\nIPv6 在隧道内阻断；排除的应用使用直连。Little 普通请求绕过 VPN，网络检测显式经过当前节点。隧道运行 ≠ 已验证互联网连通。"),13,MUTED));updateStatus();
 }
 private void updateStatus(){if(status==null)return;String label=t("读取状态…");if(ready){label=state.equals("idle")?t("未连接"):state.equals("starting")?t("正在启动…"):state.equals("stopping")?t("正在断开…"):t("隧道运行中");}status.setText(label);
  String sub=!error.isEmpty()?I18n.error(error):state.equals("connected")?runningLabel+" · "+((SystemClock.elapsedRealtime()-since)/1000)+t(" 秒"):t("仅在你点击连接并授权后启动");detail.setText(sub);connect.setText(state.equals("idle")||state.equals("unknown")?t("连接"):t("断开"));connect.setEnabled(ready&&!busy&&!state.equals("stopping"));}
 private void queryStatus(){if(remote==null)return;Message q=Message.obtain(null,TunnelService.QUERY);q.replyTo=reply;try{remote.send(q);}catch(RemoteException e){ready=false;updateStatus();}}
 private boolean idle(){if(!ready||!state.equals("idle")){message(t("请先断开连接，等状态更新后再修改配置"));return false;}if(busy){message(t("正在处理上一项操作"));return false;}return true;}
 private boolean otherVpn(){ConnectivityManager cm=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);for(Network n:cm.getAllNetworks()){NetworkCapabilities caps=cm.getNetworkCapabilities(n);if(caps!=null&&caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN))return true;}return false;}
 private void connectionClick(){if(!ready||busy)return;if(!state.equals("idle")){startService(new Intent(this,TunnelService.class).setAction(TunnelService.STOP));state="stopping";updateStatus();return;}
  try{if(android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE)!=4096)throw new IllegalArgumentException(t("当前 Little 仅验证 4 KiB 内存页设备，未启动 VPN"));Node n=selected();if(n==null)throw new IllegalArgumentException(t("请先导入订阅并选择兼容节点"));String reason=TunnelConfig.reason(n,store.allowInsecure);if(!reason.isEmpty())throw new IllegalArgumentException(reason);if(otherVpn())throw new IllegalArgumentException(t("请先手动断开其它 VPN；Little 不会抢占连接"));pendingConfig=TunnelConfig.build(n,-1,store.dns,store.bypass,store.allowInsecure,store.excludedApps);pendingLabel=n.name;
   Intent permission=VpnService.prepare(this);if(permission!=null)startActivityForResult(permission,41);else startTunnel();
  }catch(Exception e){message(I18n.error(e.getMessage()));}}
 private void startTunnel(){if(pendingConfig==null||!ready||!state.equals("idle"))return;try{Node current=selected();if(current==null||!pendingConfig.equals(TunnelConfig.build(current,-1,store.dns,store.bypass,store.allowInsecure,store.excludedApps))){message(t("节点列表已更新，请重新选择"));return;}if(otherVpn()){message(t("请先断开其它 VPN"));return;}Intent i=new Intent(this,TunnelService.class).setAction(TunnelService.START).putExtra("config",pendingConfig).putExtra("label",pendingLabel);if(Build.VERSION.SDK_INT>=26)startForegroundService(i);else startService(i);state="starting";updateStatus();}catch(Exception e){message(t("系统拒绝启动，请重新打开应用后再试"));}finally{pendingConfig=null;pendingLabel=null;}}
 private void nodes(){LinearLayout c=card();title(c,t("节点"));Store.Profile p=store.current();if(p==null){c.addView(text(t("请先添加一个订阅"),15,MUTED));c.addView(button(t("添加订阅"),()->{tab=2;render();}));return;}c.addView(text(p.name,13,MUTED));Importer.Result r;try{r=nodesForCurrent();}catch(Exception e){c.addView(text(t("订阅解析失败，请更新或重新导入"),14,MUTED));return;}
  c.addView(text(I18n.importSummary(r,store.allowInsecure),13,MUTED));EditText search=new EditText(this);search.setSingleLine(true);search.setHint(t("搜索节点名称 / 协议"));search.setText(query);c.addView(search);LinearLayout list=column();c.addView(list);Runnable display=()->fillNodes(list,r);search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int count,int after){}public void onTextChanged(CharSequence s,int a,int before,int count){query=s.toString();page=0;display.run();}public void afterTextChanged(Editable e){}});display.run();
 }
 private void fillNodes(LinearLayout list,Importer.Result r){list.removeAllViews();List<Node> filtered=new ArrayList<>();for(Node n:r.nodes)if((n.name+" "+n.type).toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT)))filtered.add(n);int pages=Math.max(1,(filtered.size()+39)/40);page=Math.min(page,pages-1);
  for(int i=page*40;i<Math.min(filtered.size(),(page+1)*40);i++){Node n=filtered.get(i);String why=TunnelConfig.reason(n,store.allowInsecure),key=LeafConfig.key(n);Button b=button((key.equals(store.selected)?"● ":"")+n.name+"\n"+n.type.toUpperCase(Locale.ROOT)+(why.isEmpty()?(TunnelConfig.requestsInsecure(n)?t(" · 不校验证书"):""):t(" · 不兼容")),()->{
   if(!why.isEmpty()){message(I18n.error(why));return;}if(!idle())return;if(nodesForCurrent()!=r){message(t("节点列表已更新，请重新选择"));render();return;}store.selected=key;if(save())fillNodes(list,r);
  });b.setTextColor(why.isEmpty()?INK:MUTED);b.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);b.setMinHeight(dp(64));list.addView(b);}
  LinearLayout paging=new LinearLayout(this);Button prev=button(t("上一页"),()->{page--;fillNodes(list,r);});prev.setEnabled(page>0);Button next=button(t("下一页"),()->{page++;fillNodes(list,r);});next.setEnabled(page+1<pages);paging.addView(prev);paging.addView(text((page+1)+" / "+pages,13,MUTED));paging.addView(next);list.addView(paging);
 }
 private void subscriptions(){LinearLayout top=card();title(top,t("订阅与导入"));top.addView(button(t("添加 URL / 粘贴节点"),this::addDialog));top.addView(button(t("从文件导入"),()->{if(!idle())return;Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,42);}));activityNotice=text(busy?t("正在读取并校验…"):t("支持 Clash、Surfboard、URI、Base64、ql"),13,MUTED);top.addView(activityNotice);subscriptionSettings();
  for(Store.Profile p:store.profiles){LinearLayout c=card();title(c,(p.id.equals(store.active)?"● ":"")+p.name);c.addView(text((p.url.isEmpty()?t("本地导入"):t("订阅 URL 已保存在应用私有目录"))+t("\n更新：")+android.text.format.DateFormat.format("yyyy-MM-dd HH:mm",p.updated),12,MUTED));
   if(!p.url.isEmpty())c.addView(text(t("自动检查：")+(p.autoChecked>0?android.text.format.DateFormat.format("yyyy-MM-dd HH:mm",p.autoChecked)+" · ":"")+t(SubscriptionUpdate.status(p.autoResult)),12,MUTED));
    c.addView(button(t("使用此订阅"),()->{if(!idle())return;store.active=p.id;store.selected="";cached=null;if(save()){chooseFirst();save();tab=1;render();}}));
   if(!p.url.isEmpty())c.addView(button(t("更新"),()->{if(!idle())return;updateSubscription(p);}));
   c.addView(button(t("删除"),()->{if(!idle())return;new AlertDialog.Builder(this).setTitle(t("删除订阅？")).setMessage(t("仅删除 Little 内的「")+p.name+t("」及其节点；不影响完整版。")).setNegativeButton(t("取消"),null).setPositiveButton(t("删除"),(d,w)->{if(!idle())return;store.profiles.remove(p);if(p.id.equals(store.active)){store.active="";store.selected="";cached=null;}if(save())render();}).show();}));
  }
 }
 private void addDialog(){if(!idle())return;LinearLayout fields=column();fields.setPadding(dp(20),dp(4),dp(20),0);EditText name=new EditText(this);name.setSingleLine(true);name.setHint(t("订阅名称（可选）"));fields.addView(name);EditText content=new EditText(this);content.setHint(t("HTTP(S) URL 或节点内容"));content.setMinLines(3);content.setMaxLines(8);content.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);fields.addView(content);
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle(t("添加到 Little")).setView(fields).setNegativeButton(t("取消"),null).setPositiveButton(t("导入"),null).create();dialog.setOnShowListener(d->dialog.getButton(-1).setOnClickListener(v->{String value=content.getText().toString().trim(),label=name.getText().toString().trim();if(value.isEmpty())return;boolean url=value.startsWith("https://")||value.startsWith("http://");if(url)try{Download.validate(value);}catch(Exception e){message(I18n.error(e.getMessage()));return;}dialog.dismiss();Runnable work=()->importAsync(label,url?value:"",()->url?Download.get(value):value,null);if(value.startsWith("http://"))new AlertDialog.Builder(this).setTitle(t("明文 HTTP 订阅")).setMessage(t("网络中间人可能读取或篡改订阅，包括节点密码。建议使用 HTTPS。仍然导入？")).setNegativeButton(t("取消"),null).setPositiveButton(t("继续"),(x,w)->work.run()).show();else work.run();}));dialog.show();
 }
 private interface InputJob{String read()throws Exception;}
 private void updateSubscription(Store.Profile p){int rev=p.revision;String id=p.id;importAsync(p.name,p.url,()->Download.get(p.url),new String[]{id,String.valueOf(rev)});}
 private void importAsync(String name,String url,InputJob job,String[] replacement){if(busy)return;if(store.profiles.size()>=20&&replacement==null){message(t("最多保存 20 个订阅"));return;}busy=true;render();io.execute(()->{try{String raw=job.read();Importer.Result result=Importer.parse(raw);main.post(()->{if(destroyed)return;busy=false;
   new AlertDialog.Builder(this).setTitle(replacement==null?t("确认导入"):t("确认更新")).setMessage(I18n.importSummary(result,store.allowInsecure)+t("\n\n不兼容节点会保留并标明原因。Little 不导入 Clash 规则/代理组。")+(result.supported(store.allowInsecure)==0?t("\n此订阅没有兼容节点，保存后仍无法连接。"):"")).setNegativeButton(t("取消"),(d,w)->render()).setPositiveButton(t("保存"),(d,w)->{
    if(!idle())return;Store.Profile p=null;if(replacement!=null){for(Store.Profile candidate:store.profiles)if(candidate.id.equals(replacement[0])&&candidate.revision==Integer.parseInt(replacement[1]))p=candidate;if(p==null){message(t("订阅已改变，请重新更新"));return;}}
    boolean fresh=p==null;if(fresh){p=new Store.Profile();p.id=UUID.randomUUID().toString();p.name=name.isEmpty()?t("订阅 ")+(store.profiles.size()+1):name.substring(0,Math.min(80,name.length()));p.url=url;p.revision=0;store.profiles.add(p);}p.raw=raw;p.updated=System.currentTimeMillis();p.revision++;p.autoChecked=0;p.autoResult="";if(fresh){store.active=p.id;store.selected="";}cached=null;if(save()){chooseFirst();save();render();}
   }).setOnCancelListener(d->render()).show();render();});
  }catch(Exception e){main.post(()->{if(destroyed)return;busy=false;render();message(e instanceof IllegalArgumentException?I18n.error(e.getMessage()):t("读取订阅失败；未修改原订阅。请检查地址、证书与网络后重试。"));});}});
 }
 private void chooseFirst(){try{Importer.Result r=nodesForCurrent();if(r==null)return;for(Node n:r.nodes)if(LeafConfig.key(n).equals(store.selected)&&TunnelConfig.reason(n,store.allowInsecure).isEmpty())return;store.selected="";for(Node n:r.nodes)if(TunnelConfig.reason(n,store.allowInsecure).isEmpty()){store.selected=LeafConfig.key(n);break;}}catch(Exception ignored){}}
 private boolean save(){try{store.save();if(!SubscriptionJob.ensure(this,store))message(t("系统未接受自动更新任务，请重新设置后再试"));return true;}catch(Exception e){cached=null;message(t("保存失败，已尝试恢复原有数据：")+I18n.error(e.getMessage()));render();return false;}}
 private void subscriptionSettings(){
  LinearLayout c=card();title(c,t("订阅自动更新"));
  c.addView(button(store.autoUpdate?t("自动更新：开启（点击关闭）"):t("自动更新：关闭（点击开启）"),()->{
   if(busy){message(t("正在处理上一项操作"));return;}
   if(store.autoUpdate){store.autoUpdate=false;store.autoRevision++;save();render();return;}
   new AlertDialog.Builder(this).setTitle(t("开启订阅自动更新？")).setMessage(t("将定期访问已保存的 HTTP(S) 订阅地址并保存有效节点，可能使用网络流量。HTTP 地址仍为明文。失败或返回内容需确认时保留旧节点；不会连接、断开 VPN 或升级 App。确定开启？")).setNegativeButton(t("取消"),null).setPositiveButton(t("开启"),(d,w)->{if(busy){message(t("正在处理上一项操作"));return;}store.autoUpdate=true;store.autoRevision++;save();render();}).show();
  }));
  c.addView(button(t("更新间隔：")+hoursLabel(store.autoHours),()->{
   if(busy){message(t("正在处理上一项操作"));return;}int[] values={6,12,24};String[] labels={hoursLabel(6),hoursLabel(12),hoursLabel(24)};int selected=store.autoHours==6?0:store.autoHours==12?1:2;
   new AlertDialog.Builder(this).setTitle(t("更新间隔")).setSingleChoiceItems(labels,selected,(d,i)->{if(busy){message(t("正在处理上一项操作"));return;}store.autoHours=values[i];store.autoRevision++;save();d.dismiss();render();}).setNegativeButton(t("取消"),null).show();
  }));
  c.addView(button(store.autoUnmetered?t("自动更新网络：仅不计费网络"):t("自动更新网络：任何网络"),()->{
   if(busy){message(t("正在处理上一项操作"));return;}new AlertDialog.Builder(this).setTitle(t("自动更新网络")).setSingleChoiceItems(new String[]{t("仅不计费网络（通常为 Wi-Fi）"),t("任何网络（可能消耗移动流量）")},store.autoUnmetered?0:1,(d,i)->{if(busy){message(t("正在处理上一项操作"));return;}store.autoUnmetered=i==0;store.autoRevision++;save();d.dismiss();render();}).setNegativeButton(t("取消"),null).show();
  }));
  c.addView(text(t("默认关闭，每 24 小时、仅不计费网络。只更新 URL 订阅，本地导入不自动更新。Android 省电或强行停止可能延后或暂停任务；更新不打断当前连接。已选节点若被移除，下次连接前需重新选择。"),13,MUTED));
 }
 private String hoursLabel(int h){return t(h==6?"每 6 小时":h==12?"每 12 小时":"每 24 小时");}
 private void settings(){appUpdateSettings();subscriptionSettings();exclusionSettings();LinearLayout lang=card();title(lang,t("语言 / Language"));lang.addView(button(store.language.equals("zh")?"简体中文":store.language.equals("en")?"English":t("跟随系统"),()->{if(!idle())return;String[] values={"auto","zh","en"};String[] labels={t("跟随系统"),"简体中文","English"};int chosen=Arrays.asList(values).indexOf(store.language);new AlertDialog.Builder(this).setTitle(t("语言 / Language")).setSingleChoiceItems(labels,chosen,(dialog,index)->{if(!idle())return;String before=store.language;store.language=values[index];if(!save())store.language=before;I18n.setLanguage(store.language);dialog.dismiss();render();}).setNegativeButton(t("取消"),null).show();}));LinearLayout c=card();title(c,t("基础设置"));c.addView(text(t("全局代理，支持应用排除、测速、IP 检测和应用更新；不含规则数据库、广告、壁纸或加密订阅。"),13,MUTED));Switch bypass=new Switch(this);bypass.setText(t("局域网直连"));bypass.setChecked(store.bypass);c.addView(bypass);bypass.setOnCheckedChangeListener((b,checked)->{if(checked==store.bypass)return;if(!idle()){bypass.setChecked(store.bypass);return;}store.bypass=checked;save();render();});
  Switch insecure=new Switch(this);insecure.setText(t("允许节点跳过证书校验"));insecure.setChecked(store.allowInsecure);c.addView(insecure);c.addView(text(t("默认关闭。仅允许节点自身要求的跳过校验或 TUIC 禁用 SNI；不会关闭其他节点、HTTPS 订阅或 APK 签名的校验。修改前请先断开连接。"),13,MUTED));
   insecure.setOnCheckedChangeListener((b,checked)->{if(checked==store.allowInsecure)return;if(!idle()){insecure.setChecked(store.allowInsecure);return;}if(!checked){store.allowInsecure=false;pendingConfig=null;save();render();return;}insecure.setChecked(false);new AlertDialog.Builder(this).setTitle(t("允许跳过证书校验？")).setMessage(t("不再验证服务器身份时，攻击者可能冒充节点并读取或篡改流量。TUIC 的 disable-sni 也会触发此风险。仅对你信任的节点使用；普通节点仍校验证书。")).setNegativeButton(t("取消"),null).setPositiveButton(t("了解风险，允许"),(d,w)->{if(!idle())return;store.allowInsecure=true;pendingConfig=null;save();render();}).show();});
   c.addView(text(t("DNS（IPv4）"),14,INK));EditText dns=new EditText(this);dns.setSingleLine(true);dns.setText(store.dns);dns.setInputType(android.text.InputType.TYPE_CLASS_PHONE);c.addView(dns);c.addView(button(t("保存 DNS"),()->{if(!idle())return;String value=dns.getText().toString().trim();try{Node demo=new Node("socks5","check","127.0.0.1",1080);LeafConfig.build(demo,-1,value,true);store.dns=value;if(save())message(t("DNS 已保存，下次连接生效"));}catch(Exception e){message(t("请输入有效的 IPv4 DNS 地址"));}}));
  if(Build.VERSION.SDK_INT>=33)c.addView(button(t("允许连接状态通知"),()->requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},43)));
  LinearLayout info=card();title(info,t("轻连 Little 1.5"));info.addView(text(t("io.ql.little · arm64-v8a · Android 7+ / 4 KiB 页\nLeaf + 精简协议核心，全部内置无需下载。\n与轻连完整版的数据和发行通道独立。"),13,MUTED));info.addView(text(t(LeafConfig.SUPPORT),13,MUTED));info.addView(text(t("TLS 默认校验证书；设置可显式允许节点要求的例外。\nDNS 查询为普通 UDP，网络可见；IPv6 阻断。\n不会自动开启 VPN，不导入完整版数据。"),13,MUTED));info.addView(button(t("源码与发行版"),()->startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/guhaoxin123/qinglian/tree/little")))));info.addView(button(t("开源许可"),this::licenses));
 }
 private void appUpdateSettings(){LinearLayout c=card();title(c,t("应用更新"));Switch toggle=new Switch(this);toggle.setText(t("自动检查 Little 新版"));toggle.setChecked(AppUpdates.enabled(this));c.addView(toggle);toggle.setOnCheckedChangeListener((v,on)->{if(!AppUpdates.enabled(this,on)){toggle.setChecked(AppUpdates.enabled(this));message(t("更新设置保存失败"));}if(!on&&appUpdates!=null)appUpdates.pause();});c.addView(text(t("默认开启。打开应用时每 24 小时最多检查一次 Little 发行通道（含预发布）；不在后台下载。GitHub 可看到直连 IP，不上传订阅或节点。下载需确认，校验通过后仍由系统确认安装；不升级成标准版。"),13,MUTED));c.addView(button(t("检查 / 下载应用更新"),()->startActivity(new Intent(this,UpdateActivity.class))));}
 private void exclusionSettings(){LinearLayout c=card();title(c,t("排除 VPN 的应用"));c.addView(text(t("已排除应用：")+store.excludedApps.size()+"\n"+t("修改后下次连接生效。列表只保存在本机，不会上传。"),13,MUTED));c.addView(button(t("选择排除应用"),()->{if(!idle())return;busy=true;updateStatus();Set<String> selected=new TreeSet<>(store.excludedApps);io.execute(()->{try{List<AppBypassDialog.Entry> apps=AppBypassDialog.load(this,selected);main.post(()->{busy=false;if(destroyed)return;updateStatus();AppBypassDialog.show(this,apps,selected,chosen->{if(!idle())return;store.excludedApps.clear();store.excludedApps.addAll(chosen);pendingConfig=null;if(save())message(t("应用排除已保存，下次连接生效"));render();});});}catch(Exception e){main.post(()->{busy=false;if(!destroyed){updateStatus();message(t("读取应用列表失败，未修改设置"));}});}});}));}
 private void licenses(){io.execute(()->{StringBuilder out=new StringBuilder();try{for(String file:getAssets().list("licenses")){out.append("\n=== ").append(file).append(" ===\n");try(InputStream in=getAssets().open("licenses/"+file)){out.append(Store.read(in,1048576));}}}catch(Exception e){out.append(t("许可详见源码 third_party"));}main.post(()->{if(!destroyed)new AlertDialog.Builder(this).setTitle(t("开源许可")).setMessage(out.toString()).setPositiveButton(t("关闭"),null).show();});});}
 private void message(String text){if(!destroyed)new AlertDialog.Builder(this).setMessage(text==null?t("操作失败"):text).setPositiveButton(t("知道了"),null).show();}
 @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==41){if(result==RESULT_OK)startTunnel();else{pendingConfig=null;pendingLabel=null;message(t("没有取得 VPN 授权，未启动连接"));}}else if(request==42&&result==RESULT_OK&&data!=null&&data.getData()!=null){final Uri uri=data.getData();if(!idle())return;importAsync(t("文件导入"),"",()->{try(InputStream in=getContentResolver().openInputStream(uri)){if(in==null)throw new IOException();return Store.read(in,Importer.MAX_BYTES);}},null);}}
}
