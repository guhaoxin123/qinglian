package io.ghx.vpn.uitest;
import android.app.*;import android.content.*;import android.view.*;import android.widget.*;import io.ghx.vpn.core.*;import io.ghx.vpn.ui.*;import java.io.*;import java.util.*;
final class SubscriptionDialogAudit {
 static int checks;static AlertDialog active;static int commits;static Profile saved;static EditText cancelledKey;
 static void check(boolean value,String name){checks++;if(!value)throw new AssertionError(name);}
 static void fields(View v,List<EditText> out){if(v instanceof EditText)out.add((EditText)v);if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)fields(g.getChildAt(i),out);}}
 static List<EditText> fields(){List<EditText> out=new ArrayList<>();fields(active.getWindow().getDecorView(),out);return out;}
 static CheckBox checkbox(View v){if(v instanceof CheckBox)return (CheckBox)v;if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){CheckBox b=checkbox(g.getChildAt(i));if(b!=null)return b;}}return null;}
 static void positive(){active.getButton(-1).performClick();}static void cancel(){active.getButton(-2).performClick();}
 static int run(final Instrumentation ins)throws Exception {
  checks=commits=0;saved=null;final Context base=ins.getTargetContext();check(base.getPackageName().equals("io.ghx.vpn.uitest"),"isolated package");check(base.checkSelfPermission(android.Manifest.permission.INTERNET)!=android.content.pm.PackageManager.PERMISSION_GRANTED,"no network permission");if(((KeyguardManager)base.getSystemService(Context.KEYGUARD_SERVICE)).isKeyguardLocked())throw new IllegalStateException("Unlock required; no Activity launched");
  final File folder=new File(base.getFilesDir(),"editor-audit-"+UUID.randomUUID());check(folder.mkdir(),"fresh synthetic storage");final String pref="editor-audit-"+UUID.randomUUID();
  final Context c=new ContextWrapper(base){@Override public Context getApplicationContext(){return this;}@Override public File getFilesDir(){return folder;}@Override public SharedPreferences getSharedPreferences(String n,int m){return base.getSharedPreferences(pref,m);}@Override public Object getSystemService(String n){return Context.ALARM_SERVICE.equals(n)?null:super.getSystemService(n);}};
  new Prefs(c).autoUpdateMinutes(0);final SubscriptionManager manager=new SubscriptionManager(c);
  final Activity a=ins.startActivitySync(new Intent(base,DialogHostActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
  final IntervalDialog.Saved interval=new IntervalDialog.Saved(){public void save(int v){commits++;check(v==1||v==0||v==Integer.MAX_VALUE,"numeric value retained");}};
  final ProfileEditor.Saved callback=new ProfileEditor.Saved(){public void saved(Profile p){commits++;saved=p;}};
  try {
   OverrideAudit.ui(ins,new OverrideAudit.Action(){public void run(){active=IntervalDialog.show(a,720,interval);check(fields().get(0).getText().toString().equals("720"),"minutes initial value");fields().get(0).setText("37");cancel();check(commits==0,"cancel no callback");}});
   for(final String invalid:new String[]{"","2147483648","99999999999"})OverrideAudit.ui(ins,new OverrideAudit.Action(){public void run(){active=IntervalDialog.show(a,720,interval);fields().get(0).setText(invalid);positive();check(active.isShowing()&&fields().get(0).getError()!=null,"invalid minutes remains editable");check(commits==0,"invalid minutes no callback");cancel();}});
   for(final int n:new int[]{0,1,Integer.MAX_VALUE})OverrideAudit.ui(ins,new OverrideAudit.Action(){public void run(){active=IntervalDialog.show(a,720,interval);fields().get(0).setText(String.valueOf(n));positive();check(!active.isShowing(),"valid minutes dismisses");}});
   commits=0;
   OverrideAudit.ui(ins,new OverrideAudit.Action(){public void run(){active=ProfileEditor.show(a,manager,null,callback);List<EditText> e=fields();check(e.size()==3,"name URL identity fields");check((active.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0,"key window secure");check(e.get(2).getTransformationMethod() instanceof android.text.method.PasswordTransformationMethod,"key masked");check(!e.get(2).isSaveEnabled(),"key not in view state");if(android.os.Build.VERSION.SDK_INT>=26)check(e.get(2).getImportantForAutofill()==View.IMPORTANT_FOR_AUTOFILL_NO,"key autofill off");e.get(0).setText("synthetic");e.get(1).setText("file:///no");positive();check(active.isShowing()&&manager.list().isEmpty(),"invalid URL never saved");e.get(1).setText("https://example.invalid/feed");e.get(2).setText("invalid");positive();check(active.isShowing()&&manager.list().isEmpty(),"invalid identity never saved");cancelledKey=e.get(2);cancel();}});
   check(cancelledKey.length()==0&&commits==0,"cancel clears key without save");
   java.security.Provider provider=new io.ghx.vpn.crypto.bc.jce.provider.BouncyCastleProvider();final String key=io.ghx.vpn.audit.AgeAudit.identity(new com.exceptionfactory.jagged.x25519.X25519KeyPairGenerator(provider).generateKeyPair());
   OverrideAudit.ui(ins,new OverrideAudit.Action(){public void run(){active=ProfileEditor.show(a,manager,null,callback);List<EditText> e=fields();e.get(0).setText("synthetic");e.get(1).setText("https://example.invalid/feed");e.get(2).setText(key);positive();check(commits==1&&!active.isShowing(),"save commits once");check(e.get(2).length()==0,"save clears key field");}});
   final Profile original=manager.list().get(0);check(!original.ageSecret.contains(key)&&SecretStore.open("age:"+original.id,original.ageSecret).equals(key),"stored key encrypted");check(!ProfileStore.readFile(manager.store().file()).contains(key),"no plaintext identity in profile JSON");
   final String sealed=original.ageSecret;
   OverrideAudit.ui(ins,new OverrideAudit.Action(){public void run(){active=ProfileEditor.show(a,manager,original,callback);check(fields().get(2).length()==0,"stored identity never populated");fields().get(0).setText("renamed synthetic");positive();}});
   check(manager.list().get(0).ageSecret.equals(sealed),"blank keeps key");check(manager.list().get(0).name.equals("renamed synthetic"),"name persisted");
   OverrideAudit.ui(ins,new OverrideAudit.Action(){public void run(){active=ProfileEditor.show(a,manager,manager.list().get(0),callback);CheckBox remove=checkbox(active.getWindow().getDecorView());check(remove!=null,"explicit remove available");remove.setChecked(true);fields().get(2).setText(key);positive();check(active.isShowing(),"remove plus replace rejected");fields().get(2).setText("");positive();}});
   check(manager.list().get(0).ageSecret.isEmpty(),"explicit key removal");check(!Session.isCoreReady(),"no core initialized");check(new Prefs(c).activeProfile().isEmpty(),"editor never selects profile");
  }finally{OverrideAudit.ui(ins,new OverrideAudit.Action(){public void run(){if(active!=null)active.dismiss();a.finish();}});}
  return checks;
 }
}
