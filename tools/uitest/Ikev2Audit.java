package io.ghx.vpn.uitest;
import android.app.*;
import android.content.*;
import android.net.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import io.ghx.vpn.core.*;
import io.ghx.vpn.ui.*;
import java.util.*;

/** Synthetic profile/API tests only. Never invokes provision, start, stop, VPN consent or native core. */
public final class Ikev2Audit extends Instrumentation {
 private int checks;
 private String suite="headless";
 private void check(boolean v,String n){checks++;if(!v)throw new AssertionError(n);}
 private ProtocolProfile psk(){ProtocolProfile p=new ProtocolProfile();p.server="vpn.example.invalid";p.identity="audit@example.invalid";p.psk="synthetic-only-psk";return p;}
 private void rejected(ProtocolProfile p,String n){boolean refused=false;try{p.validate();}catch(IllegalArgumentException e){refused=true;}check(refused,n);}
 @Override public void onCreate(Bundle args){super.onCreate(args);if(args!=null)suite=args.getString("suite","headless");start();}
 @Override public void onStart(){Bundle result=new Bundle();try{
  Context base=getTargetContext();check(base.getPackageName().equals("io.ghx.vpn.uitest"),"isolated package");check(base.checkSelfPermission(android.Manifest.permission.INTERNET)!=android.content.pm.PackageManager.PERMISSION_GRANTED,"no network permission");
  check(Build.VERSION.SDK_INT>=30,"Android API required for builder audit");
  final String prefix="ike-audit-"+UUID.randomUUID()+"-";
  final Context c=new ContextWrapper(base){@Override public SharedPreferences getSharedPreferences(String n,int mode){return super.getSharedPreferences(prefix+n,mode);}};
  Map<String,?> before=c.getSharedPreferences("protocol-profile",0).getAll();
  check(ProtocolProfile.load(c).type==ProtocolProfile.IKE_PSK,"default IKE PSK");check(before.equals(c.getSharedPreferences("protocol-profile",0).getAll()),"load never writes");
  ProtocolProfile p=psk();Ikev2VpnProfile built=Ikev2Backend.build(p);
  check(built.getServerAddr().equals(p.server)&&built.getUserIdentity().equals(p.identity),"builder endpoint and identity");
  check(Arrays.equals(built.getPresharedKey(),p.psk.getBytes(java.nio.charset.StandardCharsets.UTF_8)),"PSK literal UTF8");
  check(!built.isBypassable()&&built.isMetered()&&built.getMaxMtu()==1280,"conservative routing and MTU");
  for(String host:new String[]{"example.invalid","192.0.2.1","2001:db8::1","vpn.example.invalid."}){p=psk();p.server=host;p.validate();checks++;}
  for(String host:new String[]{"","https://vpn.example.invalid","vpn.example.invalid:500","vpn.example.invalid/path","vpn.example.invalid@other.invalid","256.1.1.1","1.2.3","-bad.invalid","a..invalid","2001:db8:::1","[2001:db8::1]","vpn.example.invalid\nother"}){p=psk();p.server=host;rejected(p,"invalid host");}
  p=psk();p.type=ProtocolProfile.L2TP;rejected(p,"L2TP not falsely offered");p=psk();p.type=999;rejected(p,"unknown type");p=psk();p.psk="";rejected(p,"empty PSK");p=psk();p.identity="";rejected(p,"empty identity");p=psk();p.identity=" audit";rejected(p,"identity whitespace");p=psk();p.server=null;rejected(p,"null endpoint");
  p=psk();p.save(c);String ciphertext=c.getSharedPreferences("protocol-profile",0).getString("sealed","");
  check(ciphertext.startsWith("v1.")&&!ciphertext.contains(p.psk)&&!ciphertext.contains(p.server),"entire profile encrypted");
  ProtocolProfile restored=ProtocolProfile.load(c);check(restored.psk.equals(p.psk)&&restored.identity.equals(p.identity)&&restored.server.equals(p.server),"Keystore roundtrip");
  p.psk="";p.keepUnchangedSecrets(restored);check(p.psk.equals(restored.psk),"same endpoint retains secret");
  for(int change=0;change<3;change++){p=psk();p.psk="";if(change==0)p.server="other.invalid";if(change==1)p.identity="other@example.invalid";if(change==2)p.type=ProtocolProfile.IKE_EAP;p.keepUnchangedSecrets(restored);check(p.psk.isEmpty(),"changed endpoint cannot inherit PSK");}
  p=psk();p.type=ProtocolProfile.IKE_EAP;p.username="synthetic-user";p.password="synthetic-password";p.psk="";
  Ikev2VpnProfile eap=Ikev2Backend.build(p);check(eap.getUsername().equals(p.username)&&eap.getPassword().equals(p.password),"EAP credentials built");check(eap.getServerRootCaCert()==null,"default system CA selection");
  p.save(c);restored=ProtocolProfile.load(c);check(restored.password.equals(p.password)&&restored.psk.isEmpty(),"EAP encrypted persistence");p.password="";p.keepUnchangedSecrets(restored);check(p.password.equals(restored.password),"same EAP account retains password");p.password="";p.username="changed-user";p.keepUnchangedSecrets(restored);check(p.password.isEmpty(),"changed EAP account requires password");rejected(p,"EAP password required");
  p=restored;p.caPem="not a certificate";boolean badCa=false;try{Ikev2Backend.build(p);}catch(Exception expected){badCa=true;}check(badCa,"bad CA rejected locally");
  final ProtocolProfile fixture=psk();fixture.save(c);
  final ProtocolEditor[] form={null};
  OverrideAudit.ui(this,new OverrideAudit.Action(){public void run()throws Exception{
   Context themed=new android.view.ContextThemeWrapper(c,io.ghx.vpn.R.style.LitLink_Theme_Dark);form[0]=new ProtocolEditor(themed);
   EditText secret=(EditText)form[0].findViewWithTag("psk");check(secret.length()==0,"stored secret never populated");check(!secret.isSaveEnabled()&&!secret.isSaveFromParentEnabled(),"no view state secret");check(secret.getTransformationMethod() instanceof android.text.method.PasswordTransformationMethod,"masked PSK");if(Build.VERSION.SDK_INT>=26)check(secret.getImportantForAutofill()==View.IMPORTANT_FOR_AUTOFILL_NO,"autofill disabled");
   form[0].save();check(ProtocolProfile.load(c).psk.equals(fixture.psk),"blank editor retains saved key");
   ((EditText)form[0].findViewWithTag("server")).setText("other.example.invalid");boolean rejected=false;try{form[0].save();}catch(IllegalArgumentException expected){rejected=true;}check(rejected&&ProtocolProfile.load(c).server.equals(fixture.server),"changed endpoint missing secret does not save");
   secret.setText("replacement-synthetic-key");form[0].save();check(secret.length()==0,"save clears secret");check(ProtocolProfile.load(c).server.equals("other.example.invalid"),"explicit replacement saves");
   secret.setText("unsaved-secret");form[0].clearSecrets();check(secret.length()==0,"explicit clear no secret retained");
   for(int width:new int[]{320,600}){int w=Ui.dp(themed,width);form[0].measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));form[0].layout(0,0,w,form[0].getMeasuredHeight());check(form[0].getMeasuredWidth()==w&&form[0].getMeasuredHeight()>0,"responsive form measure");}
  }});
  check(c.getSharedPreferences("protocol-state",0).getAll().isEmpty(),"save never writes connection state");
  if(suite.equals("dialogs"))dialogs(base);
  check(!Session.isCoreReady(),"native core never initialized");check(!io.ghx.vpn.svc.TunnelService.isRunning()&&!io.ghx.vpn.svc.TunnelService.isStarting(),"proxy service never started");
  result.putString("stream","PASS: "+checks+" isolated IKEv2 profile, encryption, form and "+suite+" checks. No provision, VPN consent, connection, native core or network.\n");finish(Activity.RESULT_OK,result);
 }catch(Throwable e){StringBuilder detail=new StringBuilder("FAIL after "+checks+" checks: ");for(Throwable cause=e;cause!=null;cause=cause.getCause()){detail.append(cause.getClass().getSimpleName()).append(": ").append(cause.getMessage()).append('\n');for(StackTraceElement frame:cause.getStackTrace())if(frame.getClassName().startsWith("io.ghx.vpn"))detail.append("  ").append(frame).append('\n');}result.putString("stream",detail.toString());finish(Activity.RESULT_CANCELED,result);}}
 private void dialogs(final Context base)throws Exception{
  if(((KeyguardManager)base.getSystemService(Context.KEYGUARD_SERVICE)).isKeyguardLocked())throw new IllegalStateException("Unlock required for isolated UI; no Activity launched");
  check(Ikev2Backend.supported(base),"device advertises system IPsec tunnels");
  // Reset only synthetic test-package state: never provision/start/stop any Android VPN.
  if(!base.getPackageName().equals("io.ghx.vpn.uitest"))throw new AssertionError("test storage only");
  ProtocolGuard.platformRequested(base,false);check(!ProtocolGuard.busy(base),"fresh synthetic connection state");
  psk().save(base);final Map<String,?> stateBefore=base.getSharedPreferences("protocol-state",0).getAll();
  final Activity a=startActivitySync(new Intent().setClassName(base,"io.ghx.vpn.Ikev2Activity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
  try{
   OverrideAudit.ui(this,new OverrideAudit.Action(){public void run()throws Exception{
    check((a.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0,"credential page secure");
    java.lang.reflect.Method refresh=a.getClass().getDeclaredMethod("refresh");refresh.setAccessible(true);
    ProtocolGuard.platformRequested(base,true);refresh.invoke(a);check(!a.getWindow().getDecorView().findViewWithTag("connect").isEnabled(),"saved request disables duplicate connect");
    ProtocolGuard.platformRequested(base,false);refresh.invoke(a);check(a.getWindow().getDecorView().findViewWithTag("connect").isEnabled(),"idle state reenables connect without provisioning");
    View decor=a.getWindow().getDecorView();((EditText)decor.findViewWithTag("psk")).setText("ui-synthetic-key");decor.findViewWithTag("save").performClick();check(ProtocolProfile.load(base).psk.equals("ui-synthetic-key"),"save button local commit");
    check(decor.findViewWithTag("connect").isEnabled(),"save immediately enables explicit connect; pending="+OverrideAudit.get(a,"pending")+", running="+io.ghx.vpn.svc.TunnelService.isRunning()+", starting="+io.ghx.vpn.svc.TunnelService.isStarting()+", busy="+ProtocolGuard.busy(a)+", platform="+ProtocolGuard.platformActive(a)+", profile="+ProtocolProfile.exists(a)+", status="+Ikev2Backend.status(a));decor.findViewWithTag("connect").performClick();
    AlertDialog d=(AlertDialog)OverrideAudit.get(a,"confirmation");check(d!=null&&d.isShowing(),"explicit confirmation before provisioning");d.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
   }});
   check(stateBefore.equals(base.getSharedPreferences("protocol-state",0).getAll()),"confirmation cancel no connection state");
   OverrideAudit.ui(this,new OverrideAudit.Action(){public void run()throws Exception{
    java.lang.reflect.Method callback=a.getClass().getDeclaredMethod("onActivityResult",int.class,int.class,Intent.class);callback.setAccessible(true);callback.invoke(a,730,Activity.RESULT_CANCELED,null);callback.invoke(a,730,Activity.RESULT_OK,null);check(!(Boolean)OverrideAudit.get(a,"pending")&&(Long)OverrideAudit.get(a,"lease")==0L,"unsolicited results never authorize start");
    java.lang.reflect.Field pending=a.getClass().getDeclaredField("pending"),lease=a.getClass().getDeclaredField("lease");pending.setAccessible(true);lease.setAccessible(true);
    long cancelled=ProtocolGuard.claim(base,"ikev2");check(cancelled!=0,"synthetic pending request acquired without provisioning");pending.setBoolean(a,true);lease.setLong(a,cancelled);
    callback.invoke(a,730,Activity.RESULT_CANCELED,null);check(!ProtocolGuard.owns("ikev2",cancelled)&&!(Boolean)OverrideAudit.get(a,"pending"),"cancelled consent releases live request");
    callback.invoke(a,730,Activity.RESULT_OK,null);check(!(Boolean)OverrideAudit.get(a,"pending"),"late success after cancel ignored");
    ((EditText)a.getWindow().getDecorView().findViewWithTag("psk")).setText("never-persist-draft");Bundle saved=new Bundle();callActivityOnSaveInstanceState(a,saved);check(!saved.toString().contains("never-persist-draft"),"draft not in saved Activity state");
    long ending=ProtocolGuard.claim(base,"ikev2");check(ending!=0,"synthetic lifecycle request acquired");pending.setBoolean(a,true);lease.setLong(a,ending);
   }});
  }finally{
   final java.util.concurrent.CountDownLatch destroyed=new java.util.concurrent.CountDownLatch(1);
   final Application.ActivityLifecycleCallbacks callback=new Application.ActivityLifecycleCallbacks(){
    public void onActivityDestroyed(Activity value){if(value==a)destroyed.countDown();}
    public void onActivityCreated(Activity value,Bundle state){}public void onActivityStarted(Activity value){}public void onActivityResumed(Activity value){}public void onActivityPaused(Activity value){}public void onActivityStopped(Activity value){}public void onActivitySaveInstanceState(Activity value,Bundle state){}
   };
   a.getApplication().registerActivityLifecycleCallbacks(callback);
   try{OverrideAudit.ui(this,new OverrideAudit.Action(){public void run(){if(a.isDestroyed())destroyed.countDown();else a.finish();}});check(destroyed.await(10,java.util.concurrent.TimeUnit.SECONDS),"bounded destruction callback");}
   finally{a.getApplication().unregisterActivityLifecycleCallbacks(callback);}
  }
  OverrideAudit.ui(this,new OverrideAudit.Action(){public void run(){check(a.isDestroyed(),"activity destroyed");check(!ProtocolGuard.busy(base),"destroy releases pending request");check(((EditText)a.getWindow().getDecorView().findViewWithTag("psk")).length()==0,"leaving clears unsaved secret");}});
  check(stateBefore.equals(base.getSharedPreferences("protocol-state",0).getAll()),"lifecycle leaves VPN state unchanged");
 }
}
