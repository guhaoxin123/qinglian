package io.ghx.vpn.uitest;
import android.content.Context;
import android.content.SharedPreferences;
import io.ghx.vpn.core.ConfigOverrides;
import io.ghx.vpn.core.OverrideStore;
import java.util.*;
/** Real Android preference persistence, confined to a synthetic named test file. */
final class OverrideAudit {
    static int checks;
    static void check(boolean value,String message){checks++;if(!value)throw new AssertionError(message);}
    static Object get(Object target,String name)throws Exception{java.lang.reflect.Field f=target.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(target);}
    static void open(android.app.Activity a,String key)throws Exception{java.lang.reflect.Method m=a.getClass().getDeclaredMethod("open",ConfigOverrides.Field.class,String.class);m.setAccessible(true);m.invoke(a,ConfigOverrides.field(key),null);}
    interface Action { void run()throws Exception; }
    static void ui(android.app.Instrumentation ins,final Action action)throws Exception{
        final Throwable[] error={null};ins.runOnMainSync(new Runnable(){public void run(){try{action.run();}catch(Throwable t){error[0]=t;}}});
        ins.waitForIdleSync();if(error[0]!=null)throw new Exception("Dialog audit failed",error[0]);
    }
    static android.app.AlertDialog dialog(android.app.Activity a)throws Exception{return (android.app.AlertDialog)get(a,"editor");}
    static int dialogs(final android.app.Instrumentation ins)throws Exception{
        checks=0;final Context c=ins.getTargetContext();
        check(c.getPackageName().equals("io.ghx.vpn.uitest"),"isolated test package only");
        check(c.checkSelfPermission(android.Manifest.permission.INTERNET)!=android.content.pm.PackageManager.PERMISSION_GRANTED,"test package has no network permission");
        if (((android.app.KeyguardManager)c.getSystemService(Context.KEYGUARD_SERVICE)).isKeyguardLocked())
            throw new IllegalStateException("Dialog audit requires an unlocked screen; no activity launched");
        new OverrideStore(c).reset();
        final android.app.Activity a=ins.startActivitySync(new android.content.Intent().setClassName(c,"io.ghx.vpn.OverridesActivity").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            for(final ConfigOverrides.Field f:ConfigOverrides.FIELDS){
                ui(ins,new Action(){public void run()throws Exception{open(a,f.key);check(dialog(a).isShowing(),"open editor "+f.key);dialog(a).dismiss();}});
            }
            ui(ins,new Action(){public void run()throws Exception{open(a,"mixed-port");((android.widget.EditText)get(a,"input")).setText("1");dialog(a).getButton(-1).performClick();check(dialog(a).isShowing()&&((android.widget.EditText)get(a,"input")).getError()!=null,"invalid port remains editable");}});
            check(!new OverrideStore(c).snapshot().has("mixed-port"),"invalid port not saved");
            ui(ins,new Action(){public void run()throws Exception{((android.widget.EditText)get(a,"input")).setText("8088");dialog(a).getButton(-1).performClick();}});
            check(new OverrideStore(c).snapshot().integer("mixed-port",0)==8088,"positive save commits port");
            ui(ins,new Action(){public void run()throws Exception{open(a,"mixed-port");dialog(a).getButton(-3).performClick();}});
            check(!new OverrideStore(c).snapshot().has("mixed-port"),"neutral unchanged removes port");
            ui(ins,new Action(){public void run()throws Exception{open(a,"allow-lan");android.widget.ListView list=dialog(a).getListView();list.performItemClick(null,1,1);}});
            check(new OverrideStore(c).snapshot().bool("allow-lan",false),"choice commits without text input");
            final android.os.Bundle saved=new android.os.Bundle();
            ui(ins,new Action(){public void run()throws Exception{
                open(a,"secret");android.widget.EditText edit=(android.widget.EditText)get(a,"input");edit.setText("synthetic-draft-secret");
                check(edit.getTransformationMethod() instanceof android.text.method.PasswordTransformationMethod,"password masked");
                check((dialog(a).getWindow().getAttributes().flags&android.view.WindowManager.LayoutParams.FLAG_SECURE)!=0,"sensitive dialog blocks capture");
                if(android.os.Build.VERSION.SDK_INT>=26)check(edit.getImportantForAutofill()==android.view.View.IMPORTANT_FOR_AUTOFILL_NO,"sensitive autofill disabled");
                ins.callActivityOnSaveInstanceState(a,saved);
                check(saved.getString("edit_key").equals("secret")&&saved.getString("edit_text").equals("synthetic-draft-secret"),"recreation state keeps draft");
                dialog(a).getButton(-2).performClick();
            }});
            check(!new OverrideStore(c).snapshot().has("secret"),"cancel never persists draft");
            check(!io.ghx.vpn.core.Session.isCoreReady(),"settings lifecycle never initialized core");
        }finally{ui(ins,new Action(){public void run(){a.finish();}});new OverrideStore(c).reset();}
        return checks;
    }
    static int run(Context base)throws Exception{
        final SharedPreferences sp=base.getSharedPreferences("override-synthetic",Context.MODE_PRIVATE);
        sp.edit().clear().commit();
        Context c=new android.content.ContextWrapper(base){
            @Override public Context getApplicationContext(){return this;}
            @Override public SharedPreferences getSharedPreferences(String name,int mode){return sp;}
        };
        sp.edit().putInt("mixedPort",8888).putBoolean("allowLan",true).putString("selectedNode","synthetic-choice")
            .putString("mode","global").putInt("autoUpdateMinutes",30).putString("appearance","synthetic-theme").commit();
        Map<String,?> original=sp.getAll();
        final OverrideStore store=new OverrideStore(c);ConfigOverrides migrated=store.snapshot();
        check(migrated.integer("mixed-port",0)==8888&&migrated.bool("allow-lan",false),"legacy custom values migrated");
        check(original.equals(sp.getAll()),"read/view never writes preferences");
        store.set("dns.prefer-h3","true");
        check(new OverrideStore(c).snapshot().has("mixed-port"),"migration persisted on save");
        check(new OverrideStore(c).snapshot().bool("dns.prefer-h3",false),"save survives store recreation");
        check(sp.getInt("mixedPort",0)==8888&&sp.getBoolean("allowLan",false),"legacy API stays consistent");
        Map<String,?> before=sp.getAll();boolean rejected=false;
        try{store.set("port","8888");}catch(IllegalArgumentException expected){rejected=true;}
        check(rejected&&before.equals(sp.getAll()),"invalid edit is atomic no-op");
        store.set("secret","synthetic-secret");store.set("external-controller","0.0.0.0:9090");before=sp.getAll();rejected=false;
        try{store.set("secret",null);}catch(IllegalArgumentException expected){rejected=true;}
        check(rejected&&before.equals(sp.getAll()),"cannot remove remote secret independently");
        final Throwable[] failures=new Throwable[2];
        Thread a=new Thread(new Runnable(){public void run(){try{store.set("hosts","a.invalid = 192.0.2.1");}catch(Throwable t){failures[0]=t;}}});
        Thread b=new Thread(new Runnable(){public void run(){try{store.set("log-level","warning");}catch(Throwable t){failures[1]=t;}}});a.start();b.start();a.join(3000);b.join(3000);
        check(!a.isAlive()&&!b.isAlive()&&failures[0]==null&&failures[1]==null,"concurrent saves complete");
        check(store.snapshot().has("hosts")&&store.snapshot().has("log-level"),"concurrent field saves not lost");
        ConfigOverrides saved=store.snapshot();store.reset();
        check(store.snapshot().size()==0,"reset all yields all unchanged");
        check(saved.has("secret")&&saved.integer("mixed-port",0)==8888,"already loaded immutable snapshot unchanged");
        check(sp.getInt("mixedPort",0)==7890&&!sp.getBoolean("allowLan",true),"reset default port and LAN");
        check(new OverrideStore(c).snapshot().size()==0,"reset does not remigrate stale values");
        for(String key:new String[]{"selectedNode","mode","autoUpdateMinutes","appearance"})check(original.get(key).equals(sp.getAll().get(key)),"unrelated preference retained: "+key);
        store.set("secret","");store.set("authentication","");
        check(store.snapshot().has("secret")&&store.snapshot().text("secret","x").isEmpty(),"empty secret persists distinct from absent");
        check(store.snapshot().has("authentication"),"empty list persists");
        store.set("secret",null);check(!store.snapshot().has("secret"),"per-field unchanged removes only own key");
        sp.edit().clear().commit();return checks;
    }
}
